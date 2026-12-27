/*
 * 휴대폰 무선 연결(QR) — 웹 쪽 연결 층.
 *
 * 흐름: 웹이 방 번호 + 비밀을 만들어 QR로 보여 준다 → 휴대폰이 찍어 같은 방에 들어온다 →
 * 공개 중계(MQTT over WSS)로 WebRTC 연결 정보를 주고받는다(비밀로 암호화 · 위조 검사) →
 * 둘 사이에 데이터 채널이 열리면 중계는 끊고, 파일은 그 채널(DTLS 암호화)로만 오간다.
 *
 * 중계 서버는 방 번호(무작위)와 암호문만 본다. 파일 · 비밀은 지나가지 않는다.
 * 「이 컴퓨터 기억」: 휴대폰이 채널로 새 방 · 새 비밀을 건네면(`keep`) 앱이 적은 뒤 답한다(`kept`). 다음부터는 QR과 함께 그 방에서도 기다린다.
 * 무엇을 적고 버릴지는 앱(Kept.kt)이 정하고, 여기서는 앱이 준 방(`webRooms`)만 연다. 이 쪽지들을 모르는 옛 앱 · 옛 웹은 그냥 버린다.
 *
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
  // 뒤에 있는 탭의 타이머는 1분에 한 번까지 느려진다. 그래도 중계가 이 창을 끊지 않게 넉넉히 잡는다.
  const KEEPALIVE_S = 150;
  const SILENT_MS = 130000;     // 중계가 이만큼 말이 없으면(ping의 답도 없음) 죽은 것으로 보고 다시 붙는다
  const RELAY_GRACE_MS = 1500;  // 중계 하나가 붙은 뒤 다른 하나를 기다려 주는 시간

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
  /** 중계 하나에 붙어 [topics]를 모두 듣는다. 못 붙으면 null. 붙은 뒤 저절로 끊기면 onDrop. */
  function mqttConnect(url, topics, onPayload, onDrop) {
    return new Promise((resolve) => {
      let ws, ping, done = false, up = false, closing = false, lastRx = Date.now();
      const finish = (v) => { if (!done) { done = true; resolve(v); } };
      try { ws = new WebSocket(url, 'mqtt'); } catch (e) { return finish(null); }
      ws.binaryType = 'arraybuffer';
      const timer = setTimeout(() => { try { ws.close(); } catch (e) {} finish(null); }, 8000);
      const client = {
        publish(topic, bytes) { if (ws.readyState === 1) ws.send(mqttPacket(0x30, [mqttStr(topic), bytes])); },
        close() { closing = true; clearInterval(ping); try { if (ws.readyState === 1) ws.send(new Uint8Array([0xE0, 0])); ws.close(); } catch (e) {} },
      };
      ws.onopen = () => {
        const vh = new Uint8Array([0, 4, 77, 81, 84, 84, 4, 0x02, KEEPALIVE_S >> 8, KEEPALIVE_S & 255]);
        ws.send(mqttPacket(0x10, [vh, mqttStr('civ-' + hex(rand(6)))]));
      };
      ws.onmessage = (ev) => {
        lastRx = Date.now();
        let b = new Uint8Array(ev.data), i = 0;
        while (i < b.length) {
          const type = b[i] >> 4, qos = (b[i] >> 1) & 3; let mul = 1, len = 0, j = i + 1, d;
          do { d = b[j++]; len += (d & 127) * mul; mul *= 128; } while (d & 128);
          const body = b.slice(j, j + len); i = j + len;
          if (type === 2) { // CONNACK
            if (body[1] !== 0) { clearTimeout(timer); finish(null); return; }
            ws.send(mqttPacket(0x82, [new Uint8Array([0, 1]), ...topics.flatMap((t) => [mqttStr(t), new Uint8Array([0])])]));
          } else if (type === 9) { // SUBACK
            clearTimeout(timer);
            up = true;
            ping = setInterval(() => {
              if (Date.now() - lastRx > SILENT_MS) { try { ws.close(); } catch (e) {} dropped(); return; } // 죽은 소켓은 닫혔다는 소식도 늦다
              if (ws.readyState === 1) ws.send(new Uint8Array([0xC0, 0]));
            }, 20000);
            finish(client);
          } else if (type === 3) { // PUBLISH
            const tl = (body[0] << 8) | body[1]; let k = 2 + tl; if (qos > 0) k += 2;
            onPayload(dec.decode(body.slice(2, 2 + tl)), body.slice(k));
          }
        }
      };
      const dropped = () => { clearInterval(ping); clearTimeout(timer); finish(null); if (up && !closing) { closing = true; if (onDrop) onDrop(); } };
      ws.onerror = () => { clearTimeout(timer); finish(null); };
      ws.onclose = dropped;
    });
  }

  /**
   * 방 여럿을 함께 연다(QR의 방 + 기억한 방): 중계 둘에 붙어 암호화한 쪽지를 주고받는다(같은 쪽지는 한 번만).
   * 하나만 붙어도 시작하고, 못 붙었거나 도중에 끊긴 중계에는 쉬었다가 다시 붙는다 — 웹과 휴대폰이 서로 다른 중계 하나씩에만 붙으면 만나지 못한다.
   * rooms = [{ room, secret, … }]. 쪽지마다 그것이 온 방(x)과 이 묶음(self)을 함께 건넨다: onNote(m, x, self).
   */
  async function relayRooms(rooms, me, onNote) {
    const keys = await Promise.all(rooms.map((x) => deriveKey(x.secret, x.room)));
    const open_ = new Map(rooms.map((x, i) => [TOPIC + hex(x.room), Object.assign({}, x, { topic: TOPIC + hex(x.room), key: keys[i] })]));
    const topics = Array.from(open_.keys());
    const seen = new Set(), clients = new Set();
    let closed = false;
    const self = {
      get relays() { return clients.size; },
      async send(x, obj) {
        const bytes = await seal(x.key, Object.assign({ from: me, id: hex(rand(8)), ts: Date.now() }, obj));
        clients.forEach((c) => c.publish(x.topic, bytes));
      },
      /** test(x)가 참인 방에서 온 쪽지를 이제부터 버린다. */
      leave(test) { open_.forEach((x, t) => { if (test(x)) open_.delete(t); }); },
      close() { closed = true; clients.forEach((c) => c.close()); clients.clear(); },
    };
    self.first = open_.get(topics[0]);
    const onPayload = async (topic, bytes) => {
      const x = open_.get(topic);
      if (!x || closed) return;
      const m = await open(x.key, bytes);
      if (closed || !open_.has(topic) || !m || m.from === me || seen.has(m.id) || Math.abs(Date.now() - m.ts) > 120000) return;
      seen.add(m.id); onNote(m, x, self);
    };
    const attach = async (url, wait) => {
      if (closed) return false;
      const again = (ms) => { if (!closed) setTimeout(() => attach(url, Math.min(ms * 2, 30000)), ms); };
      let c = null;
      c = await mqttConnect(url, topics, onPayload, () => { diag('중계 끊김 — 다시 붙음'); clients.delete(c); again(3000); });
      if (!c) { again(wait); return false; }
      if (closed) { c.close(); return false; }
      clients.add(c);
      return true;
    };
    const tries = RELAYS.map((u) => attach(u, 2000));
    await Promise.race([
      Promise.all(tries),
      new Promise((r) => tries.forEach((t) => t.then((ok) => { if (ok) setTimeout(r, RELAY_GRACE_MS); }))),
    ]);
    self.ok = clients.size > 0;
    return self;
  }

  function gathered(pc) {
    return new Promise((r) => {
      if (pc.iceGatheringState === 'complete') return r();
      const t = setTimeout(r, 2500);
      pc.addEventListener('icegatheringstatechange', () => { if (pc.iceGatheringState === 'complete') { clearTimeout(t); r(); } });
    });
  }

  /** 채널이 열리면 한 번만 부른다. 브라우저가 open을 두 번 알리는 일이 있고, 그때 채널에 껍데기를 둘 씌우면 쪽지를 못 받은 첫 껍데기가 15초 뒤 멀쩡한 채널을 닫는다. */
  function whenOpen(dc, then) { let done = false; dc.onopen = () => { if (!done) { done = true; then(); } }; }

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
  /** events.kept(): 함께 기다릴 기억한 방 [{ r, k }](base64url). 방을 새로 열 때마다 묻는다. */
  function host(events) {
    let stopped = false, turn = 0, rotate, rooms, pc;
    const start = async () => {
      if (stopped) return;
      const mine = ++turn, old = () => stopped || turn !== mine;
      clearTimeout(rotate); if (rooms) rooms.close(); rooms = null; if (pc) { try { pc.close(); } catch (e) {} pc = null; }
      const room = rand(12), secret = rand(16);
      const text = 'CVL1.' + b64u(room) + '.' + b64u(secret);
      const kept = (await events.kept()).map((x) => ({ room: unb64u(x.r), secret: unb64u(x.k), kept: x.r }));
      if (old()) return;
      let joined = null; // 휴대폰 하나 · 방 하나. QR로 왔든 기억한 방으로 왔든 먼저 온 쪽에 묶인다.
      const opened = await relayRooms([{ room, secret }, ...kept], 'web', async (m, x, self) => {
        if (old()) return;
        if (m.t === 'join' && !joined) {
          diag((x.kept ? '기억한 휴대폰이 옴: ' : '휴대폰이 찍음: ') + (m.device || '?'));
          joined = { peer: m.peer, x };
          clearTimeout(rotate);
          events.state('connecting', m.device || '휴대폰');
          const my = pc = new RTCPeerConnection({ iceServers: ICE });
          const dc = my.createDataChannel('civ', { ordered: true });
          // 휴대폰은 offer의 device(이 브라우저 이름)를 보고 「이 브라우저와 연결할까요?」를 물은 뒤 answer를 보낸다
          // (확정 시안 2026-12-12 결정 2). 그래서 answer는 60초까지 기다리고, answer가 온 뒤 20초 안에 채널이 안 열리거나
          // 연결이 실패하면 새 코드로(다른 망에서 STUN만으로 안 붙는 경우 등).
          const fail = () => { if (pc === my && !old()) { events.state('connect-failed'); start(); } };
          let giveUp = setTimeout(() => { if (!my.currentRemoteDescription) fail(); }, 60000);
          joined.armGiveUp = () => { clearTimeout(giveUp); giveUp = setTimeout(() => { if (dc.readyState !== 'open') fail(); }, 20000); };
          if (DIAG) {
            my.addEventListener('iceconnectionstatechange', () => diag('ICE ' + my.iceConnectionState));
            my.addEventListener('connectionstatechange', () => diag('연결 ' + my.connectionState));
            my.addEventListener('icecandidate', (e) => { if (e.candidate) diag('내 후보 ' + (e.candidate.type || '') + ' ' + (e.candidate.protocol || '') + (e.candidate.address && /\.local$/.test(e.candidate.address) ? ' (mDNS)' : '')); });
          }
          my.addEventListener('connectionstatechange', () => { if (my.connectionState === 'failed' && dc.readyState !== 'open') { clearTimeout(giveUp); fail(); } });
          whenOpen(dc, () => {
            diag('데이터 채널 열림'); clearTimeout(giveUp);
            if (old()) return;
            self.close(); events.open(my, dc, m.device || '휴대폰', x.kept || null);
          });
          await my.setLocalDescription(await my.createOffer());
          await gathered(my);
          if (old() || pc !== my) return;
          self.send(x, { t: 'offer', to: m.peer, sdp: my.localDescription.sdp, device: browserName() });
          diag('offer 보냄 · 내 후보 ' + ((my.localDescription.sdp.match(/a=candidate:[^\r\n]*typ (\w+)/g) || []).map((c) => c.split('typ ')[1]).join(',') || '없음'));
        } else if (m.t === 'answer' && joined && x === joined.x && m.peer === joined.peer && pc && pc.signalingState === 'have-local-offer') {
          diag('휴대폰이 수락(answer) · 후보 ' + ((m.sdp.match(/a=candidate:[^\r\n]*typ (\w+)/g) || []).map((c) => c.split('typ ')[1]).join(',') || '없음'));
          joined.armGiveUp();
          await pc.setRemoteDescription({ type: 'answer', sdp: m.sdp });
        } else if (m.t === 'decline' && joined && x === joined.x && m.peer === joined.peer) {
          events.state('declined'); start();
        }
      });
      // 중계에 붙는 사이에 멈췄거나 새로 시작했다. 여기서 닫지 않으면 아무도 모르는 방이 열린 채 남는다.
      if (old()) { opened.close(); return; }
      rooms = opened;
      if (!opened.ok) {
        diag('중계 서버 연결 실패'); opened.close(); events.state('relay-failed');
        rotate = setTimeout(start, 15000); // 인터넷이 돌아오면 스스로 다시 띄운다
        return;
      }
      if (joined) return; // 방이 열리자마자 기억한 휴대폰이 들어왔다
      diag('QR 준비 · 중계 ' + opened.relays + '곳' + (kept.length ? ' · 기억한 방 ' + kept.length + '개' : ''));
      events.qr(text, Date.now() + QR_TTL_MS, opened.relays);
      if (CivLink.debug.on) CivLink.debug.lastQr = text;
      rotate = setTimeout(start, QR_TTL_MS); // 5분 지나면 새 코드(찍지 않은 코드는 버린다)
    };
    start();
    return {
      renew: start,
      /** 앱이 버린 기억한 방에서는 이제 받지 않는다. QR은 그대로. */
      trim(rs) { if (rooms) rooms.leave((x) => x.kept && !rs.includes(x.kept)); },
      stop() { stopped = true; clearTimeout(rotate); if (rooms) rooms.close(); },
    };
  }

  /** 창이 여럿이면 하나만 기억한 방에서 기다린다. 둘이 함께 답하면 휴대폰은 하나와 이어지고 다른 창은 「연결하는 중」에 머문다. 앞의 창이 닫히면 [then]. */
  const alone = { asked: false, mine: !navigator.locks };
  function askAlone(then) {
    if (alone.mine || alone.asked) return Promise.resolve();
    alone.asked = true;
    return new Promise((ready) => {
      let late = false;
      setTimeout(() => { late = true; ready(); }, 300);
      navigator.locks.request('civilight-kept', () => { alone.mine = true; ready(); if (late) then(); return new Promise(() => {}); })
        .catch(() => { alone.mine = true; ready(); });
    });
  }

  // ───────── 휴대폰(QR을 찍는 쪽) — 안드로이드 구현의 기준, 시험 페이지에서 쓴다 ─────────
  async function join(text, device, events) {
    const m0 = /^CVL1\.([A-Za-z0-9_-]+)\.([A-Za-z0-9_-]+)$/.exec(text.trim());
    if (!m0) throw new Error('Civilight 연결 코드가 아니에요');
    const room = unb64u(m0[1]), secret = unb64u(m0[2]), peer = hex(rand(8));
    let pc = null, knock;
    const relay = await relayRooms([{ room, secret }], 'phone', async (m, x, self) => {
      if (m.t === 'offer' && m.to === peer && !pc) {
        clearInterval(knock);
        pc = new RTCPeerConnection({ iceServers: ICE });
        pc.ondatachannel = (ev) => whenOpen(ev.channel, () => { self.close(); events.open(pc, ev.channel); });
        await pc.setRemoteDescription({ type: 'offer', sdp: m.sdp });
        await pc.setLocalDescription(await pc.createAnswer());
        await gathered(pc);
        self.send(x, { t: 'answer', peer, sdp: pc.localDescription.sdp });
      }
    });
    if (!relay.ok) { relay.close(); throw new Error('중계 서버에 닿지 않아요'); }
    const knockOnce = () => relay.send(relay.first, { t: 'join', peer, device });
    knockOnce(); knock = setInterval(knockOnce, 2000); // 구독이 늦게 붙어도 닿도록 몇 번 두드린다
    setTimeout(() => { clearInterval(knock); if (!pc) { relay.close(); if (events.failed) events.failed('웹이 응답하지 않아요. 코드가 바뀌었을 수 있어요.'); } }, 30000);
    setTimeout(() => { if (pc && pc.connectionState !== 'connected' && events.failed) events.failed('연결하지 못했어요. 같은 와이파이에서 다시 시도해 주세요.'); }, 50000);
  }

  // ───────── 웹 앱(Kotlin)에서 쓰는 창구: 사건은 JSON 글로 보낸다 ─────────
  const web = { cb: null, hostCtl: null, ch: null, seq: 0, pending: new Map(), files: {}, vault: null, device: null, rooms: [] };
  const emit = (o) => {
    if (DIAG) diag('→ 앱: ' + o.e + (o.s ? ' ' + o.s : '') + (o.files ? ' (파일 ' + Object.keys(o.files).length + '개)' : '') + (o.why ? ' ' + o.why : ''));
    if (!web.cb) return;
    const t = Date.now();
    let j;
    try { j = JSON.stringify(o); } catch (e) { diag('JSON 만들기 실패: ' + e.message); throw e; }
    try { web.cb(j); } catch (e) { diag('앱이 처리하다 오류(' + o.e + '): ' + (e && (e.message || e))); throw e; }
    if (DIAG && Date.now() - t > 100) diag('  앱 처리 ' + (Date.now() - t) + 'ms · 글 ' + (j.length / 1048576).toFixed(1) + 'M자');
  };

  /** kept = 기억한 방으로 들어왔으면 그 방의 이름. */
  function webOpen(pc, dc, device, kept) {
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
        case 'keep': emit({ e: 'keep', id: m.me, r: m.r, k: m.k, device }); break;
        case 'forget': emit({ e: 'forget' }); break;
        case 'bye': ch.close('bye'); break;
      }
    }, (why) => {
      if (web.ch !== ch) return;
      web.ch = null;
      emit({ e: 'lost', why, pending: Array.from(web.pending.values(), (p) => p.p) });
    });
    web.ch = ch;
    setTimeout(() => { if (web.ch === ch) emit({ e: 'route', kind: ch.kind }); }, 2500);
    // 앞 연결에서 휴대폰이 받았다고 하지 않은 것은 여기서 다시 보내지 않는다. 앱(Unsent.kt)이 쥐었다가 서재를 받은 뒤 견주어 보낸다.
    web.pending.clear();
    if (kept) emit({ e: 'entered', r: kept });
    ch.send({ t: 'ready' });
    diag('서재 요청 보냄(ready)');
    emit({ e: 'state', s: 'loading', device });
  }

  /** 보낸 차례대로 나가게 한다. 큰 파일이 칸이 비기를 기다리는 사이 뒤의 작은 것(같은 파일의 새 내용 · 지움)이 앞지르면 휴대폰에 옛것이 남는다. */
  function inLine(ch, job) { ch.line = (ch.line || Promise.resolve()).then(() => job(ch)).catch((e) => diag('보내다 오류: ' + (e && e.message))); }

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
        open: (pc, dc, device, kept) => { web.hostCtl.stop(); webOpen(pc, dc, device, kept); },
        async kept() {
          emit({ e: 'rooms' }); // 앱이 장부를 새로 읽어 webRooms로 답한다(다른 창에서 바뀌었을 수 있다)
          if (!web.rooms.length) return [];
          await askAlone(() => { if (web.hostCtl && !web.ch) emit({ e: 'alone' }); });
          return alone.mine ? web.rooms : [];
        },
      });
    },
    /** 기억한 방 [{ r, k }] 글. 이미 열어 둔 방 가운데 여기 없는 것은 곧바로 버린다. */
    webRooms(json) { web.rooms = JSON.parse(json); if (web.hostCtl) web.hostCtl.trim(web.rooms.map((x) => x.r)); },
    /** 휴대폰이 건넨 방 r을 적었다. me = 이 브라우저의 이름. 적지 못했으면 부르지 않는다(휴대폰은 기억하지 않은 것으로 안다). */
    webKept(me, r) { if (web.ch) web.ch.send({ t: 'kept', me, r }); },
    /** 이어진 휴대폰에도 이 컴퓨터를 지우라고 한다. */
    webForget() { if (web.ch) web.ch.send({ t: 'forget' }); },
    newName() { return hex(rand(12)); },
    /** 기억한 방이 새로 생겼다: 그 방들을 맡은 창이면 다시 연다(QR도 새로). 맡지 않은 창의 QR은 그대로 둔다. */
    webListenAgain() { if (web.hostCtl && alone.mine) web.hostCtl.renew(); },
    webRenew() { if (web.hostCtl) web.hostCtl.renew(); },
    webStop() { if (web.hostCtl) web.hostCtl.stop(); web.hostCtl = null; },
    /** 파일 바꿈 · 지움(b = base64, null이면 지움). 받은 번호를 돌려준다 — ack가 오면 휴대폰에 저장된 것. */
    webPut(p, b) {
      const s = ++web.seq;
      web.pending.set(s, { p, b });
      if (web.ch && web.ch.open) inLine(web.ch, (ch) => ch.sendBig({ t: b == null ? 'del' : 'put', s, p }, b));
      return s;
    },
    webPending() { return web.pending.size; },
    webLockVault() { if (web.ch) inLine(web.ch, (ch) => ch.send({ t: 'vaultLock' })); },
    webDisconnect() { if (web.ch) { const c = web.ch; web.ch = null; c.close('user'); } web.pending.clear(); },
  };
  window.CivLink = CivLink;
})();
