// Safari 27.2(WebKit 329421, JetBrains CMP-10986) 우회.
// Skiko의 skiko.mjs는 Skia 함수마다 `(...a) => (X = loadedWasm._["X"])(...a)` 꼴의 감싸개를 둔다.
// 이 꼬리 호출을 Safari 27.2의 wasm JIT가 최적화하면 0이나 1인 실수 인자가 NaN으로 바뀌어,
// Compose가 엉뚱한 크기로 재고 그려 흰 화면 · 깨진 화면이 된다(첫 1~3초는 멀쩡하다가 무너짐).
// try 안에서 부르면 꼬리 호출이 아니게 된다. 동작은 같다(잡은 오류를 그대로 다시 던진다).
// 참고: hhldiniz/Para-onde-foi-o-meu-dinheiro- PR #31, ber4444/compose-multiplatform-chess PR #190 (research/web-safari-27-2.md)
// 지울 때: WebKit 고침이 든 Safari가 널리 퍼진 뒤(고침은 WebKit main 2026-11-03, 27.2에는 없음).
const WRAPPER = /\(\.\.\.(\w+)\) => \((\w+) = loadedWasm\._\["(\w+)"\]\)\(\.\.\.\1\)/g;

module.exports = function (source) {
  let n = 0;
  const out = source.replace(WRAPPER, (_m, a, name, key) => {
    n++;
    return `(...${a}) => { try { return (${name} = loadedWasm._["${key}"])(...${a}); } catch (e) { throw e; } }`;
  });
  if (n === 0) {
    // Skiko가 감싸개 꼴을 바꾸면 우회가 조용히 사라지지 않게 빌드를 멈춘다.
    throw new Error("skiko-no-tail-call: skiko.mjs에서 감싸개를 하나도 못 찾았어요. Skiko 버전이 바뀌었는지 보세요.");
  }
  this.getLogger && this.getLogger("skiko-no-tail-call").info(`감싼 함수 ${n}개`);
  return out;
};
