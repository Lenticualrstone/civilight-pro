/*
 * 휴대폰 무선 연결(QR) — 웹 쪽 연결 층.
 *
 * 흐름: 웹이 방 번호 + 비밀을 만들어 QR로 보여 준다 → 휴대폰이 찍어 같은 방에 들어온다 →
 * 공개 중계(MQTT over WSS)로 WebRTC 연결 정보를 주고받는다(비밀로 암호화 · 위조 검사) →
 * 둘 사이에 데이터 채널이 열리면 중계는 끊고, 파일은 그 채널(DTLS 암호화)로만 오간다.
 *
 * 중계 서버는 방 번호(무작위)와 암호문만 본다. 파일 · 비밀은 지나가지 않는다.
 * 이 파일은 앱 자료형을 모른다(안드로이드 쪽도 같은 규약을 따르면 된다 — 규약: artifact 저장소 research/qr-wireless-edit.md 「규약」).
 *
 * 참고: MQTT 3.1.1(OASIS 표준) 패킷 형식 · WebRTC(W3C) · Web Crypto HKDF/AES-GCM. 외부 라이브러리는 쓰지 않았다.
 */
(function () {
  'use strict';

  const RELAYS = ['wss://broker.emqx.io:8084/mqtt', 'wss://broker.hivemq.com:8884/mqtt'];
  const ICE = [{ urls: 'stun:stun.l.google.com:19302' }];
  const TOPIC = 'civilight/link/v1/';
  const QR_TTL_MS = 5 * 60 * 1000;
  const CHUNK = 48000;          // 데이터 채널 한 번에 보내는 글자 수(브라우저 한도 256KB보다 넉넉히 작게)
  const HEARTBEAT_MS = 4000;
  const LOST_MS = 15000;

  // ───────── 진단(주소에 ?diag 가 있을 때만) ─────────
  // 다른 기기(아이패드 등)에서만 생기는 문제를 그 기기 화면에서 보려고: 연결 단계 · 받은 양 · 오류를 화면 아래에 글로 남긴다.
  // 연결 코드 · 파일 내용은 적지 않는다. 최신 줄이 맨 위(사진 한 장에 마지막 상황이 담기게).
  const DIAG = /[?&]diag\b/.test(location.search);
  const T0 = Date.now();
  const diagLines = [];
  let diagBox = null, diagStat = null;
  function diag(s) {
    if (!DIAG) return;
    diagLines.push(((Date.now() - T0) / 1000).toFixed(1) + 's ' + s);
    if (diagLines.length > 60) diagLines.shift();
    if (diagBox) diagBox.textContent = diagLines.slice().reverse().join('\n');
  }
  const rx = { msgs: 0, chars: 0, files: 0 };
  if (DIAG) {
    const mount = () => {
      const wrap = document.createElement('div');
      wrap.style.cssText = 'position:fixed;left:0;right:0;bottom:0;max-height:38vh;overflow:auto;z-index:2147483647;' +
        'background:rgba(0,0,0,.82);color:#e6e7ea;font:11px/1.45 ui-monospace,monospace;padding:8px 10px;white-space:pre-wrap;word-break:break-all;pointer-events:auto';
      diagStat = document.createElement('div'); diagStat.style.cssText = 'color:#9fe0a8;margin-bottom:4px';
      diagBox = document.createElement('div');
      wrap.appendChild(diagStat); wrap.appendChild(diagBox);
      document.documentElement.appendChild(wrap);
      diagBox.textContent = diagLines.slice().reverse().join('\n');
    };
    if (document.body) mount(); else document.addEventListener('DOMContentLoaded', mount);
    setInterval(() => {
      if (!diagStat) return;
      const m = performance && performance.memory ? ' · JS ' + Math.round(performance.memory.usedJSHeapSize / 1048576) + 'MB' : '';
      diagStat.textContent = '받음: 쪽지 ' + rx.msgs + ' · ' + (rx.chars / 1048576).toFixed(1) + 'M자 · 파일 ' + rx.files + m;
    }, 500);
    diag(navigator.userAgent);
    diag('화면 ' + innerWidth + '×' + innerHeight + ' @' + devicePixelRatio + ' · WebRTC ' + (typeof RTCPeerConnection));
    window.addEventListener('error', (e) => diag('오류: ' + (e.message || e) + (e.filename ? ' @' + e.filename.split('/').pop() + ':' + e.lineno : '')));
    window.addEventListener('unhandledrejection', (e) => { const r = e.reason; diag('처리 안 된 거부: ' + (r && (r.message || r)) ); });
  }

  // ───────── 작은 도구 ─────────
  const enc = new TextEncoder(), dec = new TextDecoder();
  const rand = (n) => crypto.getRandomValues(new Uint8Array(n));
  const hex = (b) => Array.from(b, (x) => x.toString(16).padStart(2, '0')).join('');
  function b64u(b) { let s = ''; for (const x of b) s += String.fromCharCode(x); return btoa(s).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, ''); }
  function unb64u(s) { s = s.replace(/-/g, '+').replace(/_/g, '/'); while (s.length % 4) s += '='; const r = atob(s); return Uint8Array.from(r, (c) => c.charCodeAt(0)); }
  const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

  async function deriveKey(secret, room) {
    const base = await crypto.subtle.importKey('raw', secret, 'HKDF', false, ['deriveKey']);
    return crypto.subtle.deriveKey({ name: 'HKDF', hash: 'SHA-256', salt: room, info: enc.encode('civilight-link-v1') },
      base, { name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt']);
  }
  async function seal(key, obj) {
    const iv = rand(12);
    const ct = new Uint8Array(await crypto.subtle.encrypt({ name: 'AES-GCM', iv }, key, enc.encode(JSON.stringify(obj))));
    const out = new Uint8Array(12 + ct.length); out.set(iv); out.set(ct, 12); return out;
  }
  async function open(key, bytes) {
    try {
      const pt = await crypto.subtle.decrypt({ name: 'AES-GCM', iv: bytes.slice(0, 12) }, key, bytes.slice(12));
      return JSON.parse(dec.decode(pt));
    } catch (e) { return null; } // 다른 방 · 위조 · 깨진 것은 버린다
  }

  // ───────── 최소 MQTT 3.1.1 클라이언트(QoS 0만) ─────────
  function mqttStr(s) { const b = enc.encode(s); const o = new Uint8Array(2 + b.length); o[0] = b.length >> 8; o[1] = b.length & 255; o.set(b, 2); return o; }
  function mqttPacket(first, parts) {
    const len = parts.reduce((a, p) => a + p.length, 0);
    const lb = []; let x = len; do { let d = x % 128; x = Math.floor(x / 128); if (x > 0) d |= 128; lb.push(d); } while (x > 0);
    const o = new Uint8Array(1 + lb.length + len); o[0] = first; o.set(lb, 1);
    let i = 1 + lb.length; for (const p of parts) { o.set(p, i); i += p.length; } return o;
  }
  function mqttConnect(url, topic, onPayload) {
    return new Promise((resolve) => {
      let ws, ping, done = false;
      const finish = (v) => { if (!done) { done = true; resolve(v); } };
      try { ws = new WebSocket(url, 'mqtt'); } catch (e) { return finish(null); }
      ws.binaryType = 'arraybuffer';
      const timer = setTimeout(() => { try { ws.close(); } catch (e) {} finish(null); }, 8000);
      const client = {
        publish(bytes) { if (ws.readyState === 1) ws.send(mqttPacket(0x30, [mqttStr(topic), bytes])); },
        close() { clearInterval(ping); try { if (ws.readyState === 1) ws.send(new Uint8Array([0xE0, 0])); ws.close(); } catch (e) {} },
      };
      ws.onopen = () => {
        const vh = new Uint8Array([0, 4, 77, 81, 84, 84, 4, 0x02, 0, 30]);
        ws.send(mqttPacket(0x10, [vh, mqttStr('civ-' + hex(rand(6)))]));
      };
      ws.onmessage = (ev) => {
        let b = new Uint8Array(ev.data), i = 0;
        while (i < b.length) {
          const type = b[i] >> 4, qos = (b[i] >> 1) & 3; let mul = 1, len = 0, j = i + 1, d;
          do { d = b[j++]; len += (d & 127) * mul; mul *= 128; } while (d & 128);
          const body = b.slice(j, j + len); i = j + len;
          if (type === 2) { // CONNACK
            if (body[1] !== 0) { clearTimeout(timer); finish(null); return; }
            ws.send(mqttPacket(0x82, [new Uint8Array([0, 1]), mqttStr(topic), new Uint8Array([0])]));
          } else if (type === 9) { // SUBACK
            clearTimeout(timer);
            ping = setInterval(() => { if (ws.readyState === 1) ws.send(new Uint8Array([0xC0, 0])); }, 20000);
            finish(client);
          } else if (type === 3) { // PUBLISH
            const tl = (body[0] << 8) | body[1]; let k = 2 + tl; if (qos > 0) k += 2;
            onPayload(body.slice(k));
          }
        }
      };
      ws.onerror = () => { clearTimeout(timer); finish(null); };
      ws.onclose = () => { clearInterval(ping); clearTimeout(timer); finish(null); };
    });
  }

  /** 방 하나: 중계 둘에 모두 붙고, 암호화한 쪽지를 주고받는다(같은 쪽지는 한 번만). */
  async function relayRoom(room, secret, me, onNote) {
    const key = await deriveKey(secret, room);
    const seen = new Set();
    const topic = TOPIC + hex(room);
    const clients = (await Promise.all(RELAYS.map((u) => mqttConnect(u, topic, async (bytes) => {
      const m = await open(key, bytes);
      if (!m || m.from === me || seen.has(m.id) || Math.abs(Date.now() - m.ts) > 120000) return;
      seen.add(m.id); onNote(m);
    })))).filter(Boolean);
    return {
      ok: clients.length > 0,
      relays: clients.length,
      async send(obj) {
        const bytes = await seal(key, Object.assign({ from: me, id: hex(rand(8)), ts: Date.now() }, obj));
        clients.forEach((c) => c.publish(bytes));
      },
      close() { clients.forEach((c) => c.close()); },
    };
  }

  function gathered(pc) {
    return new Promise((r) => {
      if (pc.iceGatheringState === 'complete') return r();
      const t = setTimeout(r, 2500);
      pc.addEventListener('icegatheringstatechange', () => { if (pc.iceGatheringState === 'complete') { clearTimeout(t); r(); } });
    });
  }

  /** 데이터 채널 위 글 쪽지(JSON) · 큰 내용은 나눠 보낸다. */
  function wrapChannel(pc, dc, onMsg, onLost) {
    let lastRx = Date.now(), lost = false;
    const parts = {};
    const fireLost = (why) => { diag('끊김: ' + why); if (lost) return; lost = true; clearInterval(hb); try { dc.close(); pc.close(); } catch (e) {} onLost(why); };
    dc.onmessage = (ev) => {
      lastRx = Date.now();
      if (DIAG) { rx.msgs++; rx.chars += typeof ev.data === 'string' ? ev.data.length : (ev.data && (ev.data.byteLength || ev.data.size)) || 0; if (typeof ev.data !== 'string') diag('글이 아닌 쪽지: ' + Object.prototype.toString.call(ev.data)); }
      const m = JSON.parse(ev.data);
      if (m.t === 'ping') { ch.send({ t: 'pong' }); return; }
      if (m.t === 'pong') return;
      if (m.more !== undefined) { // 나눠 온 내용 잇기
        const k = m.t + '|' + (m.s !== undefined ? m.s : m.p);
        parts[k] = (parts[k] || '') + (m.b || '');
        if (m.more) return;
        m.b = parts[k]; delete parts[k]; delete m.more;
      }
      onMsg(m);
    };
    dc.onclose = () => { diag('데이터 채널 닫힘'); fireLost('closed'); };
    dc.onerror = (e) => diag('데이터 채널 오류: ' + ((e && e.error && e.error.message) || e));
    pc.addEventListener('connectionstatechange', () => { if (pc.connectionState === 'failed' || pc.connectionState === 'closed') fireLost(pc.connectionState); });
    const hb = setInterval(() => {
      if (Date.now() - lastRx > LOST_MS) fireLost('timeout'); else ch.send({ t: 'ping' });
    }, HEARTBEAT_MS);
    const ch = {
      get open() { return !lost && dc.readyState === 'open'; },
      send(obj) { if (dc.readyState === 'open') dc.send(JSON.stringify(obj)); },
      /** obj에 b(base64 · 없으면 지움)를 붙여 보낸다. 길면 나눠서. */
      async sendBig(obj, b) {
        if (b == null || b.length <= CHUNK) { ch.send(Object.assign({}, obj, b == null ? { b: null } : { b })); return; }
        for (let i = 0; i < b.length; i += CHUNK) {
          while (dc.bufferedAmount > 1 << 20) await sleep(20);
          ch.send(Object.assign({}, obj, { b: b.slice(i, i + CHUNK), more: i + CHUNK < b.length }));
        }
      },
      async drain() { while (dc.readyState === 'open' && dc.bufferedAmount > 1 << 20) await sleep(20); },
      close(why) { ch.send({ t: 'bye' }); setTimeout(() => fireLost(why || 'bye'), 100); },
      kind: 'unknown',
    };
    // 같은 와이파이(직접)인지, 중계(TURN)인지 — 지금은 STUN만 쓰므로 직접 · 공유기 넘어 둘 중 하나.
    setTimeout(async () => {
      try {
        const st = await pc.getStats();
        st.forEach((r) => { if (r.type === 'candidate-pair' && r.state === 'succeeded' && r.nominated) {
          const l = st.get(r.localCandidateId); ch.kind = l && l.candidateType === 'host' ? 'lan' : 'internet';
        } });
      } catch (e) {}
    }, 1500);
    return ch;
  }

  /** 휴대폰 확인 창에 보일 이 브라우저 이름 — 브라우저 · OS만(예: 「Chrome · macOS」). 사용자 정보는 넣지 않는다. */
  function browserName() {
    const ua = navigator.userAgent || '';
    const brands = (navigator.userAgentData && navigator.userAgentData.brands || []).map((b) => b.brand);
    const b = /Edg\//.test(ua) ? 'Edge' : brands.includes('Whale') || /Whale\//.test(ua) ? 'Whale'
      : /SamsungBrowser\//.test(ua) ? 'Samsung Internet' : /Firefox\//.test(ua) ? 'Firefox'
      : /Chrome\//.test(ua) ? 'Chrome' : /Safari\//.test(ua) ? 'Safari' : '웹 브라우저';
    const p = (navigator.userAgentData && navigator.userAgentData.platform) || '';
    const os = /mac/i.test(p) || /Mac OS X|Macintosh/.test(ua) ? 'macOS' : /win/i.test(p) || /Windows/.test(ua) ? 'Windows'
      : /Android/.test(ua) ? 'Android' : /iPhone|iPad/.test(ua) ? 'iOS' : /cros/i.test(p) || /CrOS/.test(ua) ? 'ChromeOS'
      : /linux/i.test(p) || /Linux/.test(ua) ? 'Linux' : '';
    return os ? b + ' · ' + os : b;
  }

  // ───────── 웹(QR을 띄우는 쪽) ─────────
  function host(events) {
    let stopped = false, rotate, relay, pc;
    const start = async () => {
      if (stopped) return;
      clearTimeout(rotate); if (relay) relay.close(); if (pc) { try { pc.close(); } catch (e) {} pc = null; }
      const room = rand(12), secret = rand(16);
      const text = 'CVL1.' + b64u(room) + '.' + b64u(secret);
      let joined = null;
      relay = await relayRoom(room, secret, 'web', async (m) => {
        if (m.t === 'join' && !joined) {
          diag('휴대폰이 찍음: ' + (m.device || '?'));
          joined = m.peer;
          clearTimeout(rotate);
          events.state('connecting', m.device || '휴대폰');
          pc = new RTCPeerConnection({ iceServers: ICE });
          const dc = pc.createDataChannel('civ', { ordered: true });
          const mine = pc;
          // 휴대폰은 offer의 device(이 브라우저 이름)를 보고 「이 브라우저와 연결할까요?」를 물은 뒤 answer를 보낸다
          // (확정 시안 2026-12-12 결정 2). 그래서 answer는 60초까지 기다리고, answer가 온 뒤 20초 안에 채널이 안 열리거나
          // 연결이 실패하면 새 코드로(다른 망에서 STUN만으로 안 붙는 경우 등).
          let giveUp = setTimeout(() => { if (pc === mine && !pc.currentRemoteDescription) { events.state('connect-failed'); start(); } }, 60000);
          mine.armGiveUp = () => {
            clearTimeout(giveUp);
            giveUp = setTimeout(() => { if (pc === mine && dc.readyState !== 'open') { events.state('connect-failed'); start(); } }, 20000);
          };
          if (DIAG) {
            mine.addEventListener('iceconnectionstatechange', () => diag('ICE ' + mine.iceConnectionState));
            mine.addEventListener('connectionstatechange', () => diag('연결 ' + mine.connectionState));
            mine.addEventListener('icecandidate', (e) => { if (e.candidate) diag('내 후보 ' + (e.candidate.type || '') + ' ' + (e.candidate.protocol || '') + (e.candidate.address && /\.local$/.test(e.candidate.address) ? ' (mDNS)' : '')); });
          }
          pc.addEventListener('connectionstatechange', () => {
            if (pc === mine && pc.connectionState === 'failed' && dc.readyState !== 'open') { clearTimeout(giveUp); events.state('connect-failed'); start(); }
          });
          dc.onopen = () => { diag('데이터 채널 열림'); clearTimeout(giveUp); relay.close(); events.open(pc, dc, m.device || '휴대폰'); };
          await pc.setLocalDescription(await pc.createOffer());
          await gathered(pc);
          relay.send({ t: 'offer', to: joined, sdp: pc.localDescription.sdp, device: browserName() });
          diag('offer 보냄 · 내 후보 ' + ((pc.localDescription.sdp.match(/a=candidate:[^\r\n]*typ (\w+)/g) || []).map((c) => c.split('typ ')[1]).join(',') || '없음'));
        } else if (m.t === 'answer' && joined && m.peer === joined && pc && !pc.currentRemoteDescription) {
          diag('휴대폰이 수락(answer) · 후보 ' + ((m.sdp.match(/a=candidate:[^\r\n]*typ (\w+)/g) || []).map((c) => c.split('typ ')[1]).join(',') || '없음'));
          if (pc.armGiveUp) pc.armGiveUp();
          await pc.setRemoteDescription({ type: 'answer', sdp: m.sdp });
        } else if (m.t === 'decline' && m.peer === joined) {
          events.state('declined'); start();
        }
      });
      if (!relay.ok) { diag('중계 서버 연결 실패'); events.state('relay-failed'); return; }
      diag('QR 준비 · 중계 ' + relay.relays + '곳');
      events.qr(text, Date.now() + QR_TTL_MS, relay.relays);
      if (CivLink.debug.on) CivLink.debug.lastQr = text;
      rotate = setTimeout(start, QR_TTL_MS); // 5분 지나면 새 코드(찍지 않은 코드는 버린다)
    };
    start();
    return { renew: start, stop() { stopped = true; clearTimeout(rotate); if (relay) relay.close(); } };
  }

  // ───────── 휴대폰(QR을 찍는 쪽) — 안드로이드 구현의 기준, 시험 페이지에서 쓴다 ─────────
  async function join(text, device, events) {
    const m0 = /^CVL1\.([A-Za-z0-9_-]+)\.([A-Za-z0-9_-]+)$/.exec(text.trim());
    if (!m0) throw new Error('Civilight 연결 코드가 아니에요');
    const room = unb64u(m0[1]), secret = unb64u(m0[2]), peer = hex(rand(8));
    let pc = null, knock;
    const relay = await relayRoom(room, secret, 'phone', async (m) => {
      if (m.t === 'offer' && m.to === peer && !pc) {
        clearInterval(knock);
        pc = new RTCPeerConnection({ iceServers: ICE });
        pc.ondatachannel = (ev) => { ev.channel.onopen = () => { relay.close(); events.open(pc, ev.channel); }; };
        await pc.setRemoteDescription({ type: 'offer', sdp: m.sdp });
        await pc.setLocalDescription(await pc.createAnswer());
        await gathered(pc);
        relay.send({ t: 'answer', peer, sdp: pc.localDescription.sdp });
      }
    });
    if (!relay.ok) throw new Error('중계 서버에 닿지 않아요');
    const knockOnce = () => relay.send({ t: 'join', peer, device });
    knockOnce(); knock = setInterval(knockOnce, 2000); // 구독이 늦게 붙어도 닿도록 몇 번 두드린다
    setTimeout(() => { clearInterval(knock); if (!pc) { relay.close(); if (events.failed) events.failed('웹이 응답하지 않아요. 코드가 바뀌었을 수 있어요.'); } }, 30000);
    setTimeout(() => { if (pc && pc.connectionState !== 'connected' && events.failed) events.failed('연결하지 못했어요. 같은 와이파이에서 다시 시도해 주세요.'); }, 50000);
  }

  // ───────── 웹 앱(Kotlin)에서 쓰는 창구: 사건은 JSON 글로 보낸다 ─────────
  const web = { cb: null, hostCtl: null, ch: null, seq: 0, pending: new Map(), files: {}, vault: null, device: null };
  const emit = (o) => {
    if (DIAG) diag('→ 앱: ' + o.e + (o.s ? ' ' + o.s : '') + (o.files ? ' (파일 ' + Object.keys(o.files).length + '개)' : '') + (o.why ? ' ' + o.why : ''));
    if (!web.cb) return;
    const t = Date.now();
    let j;
    try { j = JSON.stringify(o); } catch (e) { diag('JSON 만들기 실패: ' + e.message); throw e; }
    try { web.cb(j); } catch (e) { diag('앱이 처리하다 오류(' + o.e + '): ' + (e && (e.message || e))); throw e; }
    if (DIAG && Date.now() - t > 100) diag('  앱 처리 ' + (Date.now() - t) + 'ms · 글 ' + (j.length / 1048576).toFixed(1) + 'M자');
  };

  function webOpen(pc, dc, device) {
    web.device = device; web.files = {}; web.vault = null;
    const ch = wrapChannel(pc, dc, (m) => {
      switch (m.t) {
        case 'file':
          if (DIAG) rx.files++;
          if (m.v) web.vault.files[m.p] = m.b; else web.files[m.p] = m.b;
          break;
        case 'snapEnd':
          diag('서재 다 받음: 파일 ' + Object.keys(web.files).length + '개');
          emit({ e: 'snapshot', device, files: web.files, kind: ch.kind }); web.files = {};
          break;
        case 'ack': case 'nak':
          if (web.pending.has(m.s)) { const p = web.pending.get(m.s); web.pending.delete(m.s);
            emit({ e: m.t, seq: m.s, path: p.p, why: m.why || null, pending: web.pending.size }); }
          break;
        case 'vaultOpen': web.vault = { ids: m.ids || [], files: {} }; break;
        case 'vaultEnd': emit({ e: 'vault', open: true, ids: web.vault.ids, files: web.vault.files }); web.vault = null; break;
        case 'vaultClose': emit({ e: 'vault', open: false }); break;
        case 'bye': ch.close('bye'); break;
      }
    }, (why) => {
      if (web.ch !== ch) return;
      web.ch = null;
      emit({ e: 'lost', why, pending: Array.from(web.pending.values(), (p) => p.p) });
    });
    web.ch = ch;
    setTimeout(() => emit({ e: 'route', kind: ch.kind }), 2500);
    (async () => {
      // 끊기기 전에 휴대폰이 받았다고 하지 않은 것부터 다시 보내고, 다 보낸 뒤 서재를 달라고 한다.
      for (const [s, p] of web.pending) await ch.sendBig({ t: p.b == null ? 'del' : 'put', s, p: p.p }, p.b);
      ch.send({ t: 'ready' });
      diag('서재 요청 보냄(ready)');
      emit({ e: 'state', s: 'loading', device });
    })();
  }

  const CivLink = {
    /** 시험용(주소에 ?linkdebug 가 있을 때만 값을 남김 — 평소에는 연결 코드를 창에 두지 않는다). */
    debug: { on: /[?&]linkdebug\b/.test(location.search), lastQr: null, qrMatrix: null },
    host, join, wrapChannel,
    /** 웹 앱: 연결 대기를 시작한다(코드는 5분마다 새로). cb(json) = 사건. */
    webStart(cb) {
      web.cb = cb;
      if (web.hostCtl) web.hostCtl.stop();
      web.hostCtl = host({
        qr: (text, expires, relays) => emit({ e: 'qr', text, expires, relays }),
        state: (s, device) => emit({ e: 'state', s, device: device || null }),
        open: (pc, dc, device) => { web.hostCtl.stop(); webOpen(pc, dc, device); },
      });
    },
    webRenew() { if (web.hostCtl) web.hostCtl.renew(); },
    webStop() { if (web.hostCtl) web.hostCtl.stop(); web.hostCtl = null; },
    /** 파일 바꿈 · 지움(b = base64, null이면 지움). 받은 번호를 돌려준다 — ack가 오면 휴대폰에 저장된 것. */
    webPut(p, b) {
      const s = ++web.seq;
      web.pending.set(s, { p, b });
      if (web.ch && web.ch.open) web.ch.sendBig({ t: b == null ? 'del' : 'put', s, p }, b);
      return s;
    },
    webPending() { return web.pending.size; },
    webLockVault() { if (web.ch) web.ch.send({ t: 'vaultLock' }); },
    webDisconnect() { if (web.ch) { const c = web.ch; web.ch = null; c.close('user'); } web.pending.clear(); },
    webDropPending() { web.pending.clear(); },
  };
  window.CivLink = CivLink;
})();
