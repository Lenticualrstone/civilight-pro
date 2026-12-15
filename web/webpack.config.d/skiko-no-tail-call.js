// Safari 27.2 흰 화면 우회 — web/webpack/skiko-no-tail-call.cjs 설명 참고.
// 이 파일은 Kotlin Gradle 플러그인이 build/wasm/packages/civilight/webpack.config.js에 이어 붙인다(__dirname = 그 폴더).
;(function () {
  const path = require("path");
  const loader = path.resolve(__dirname, "../../../../web/webpack/skiko-no-tail-call.cjs");
  config.module = config.module || {};
  config.module.rules = config.module.rules || [];
  config.module.rules.push({ test: /[\\/]skiko\.mjs$/, use: [{ loader }] });

  // 압축(Terser) 뒤 결과물에 꼬리 호출 감싸개가 남았으면 빌드를 멈춘다.
  const TAIL = /=>\([A-Za-z_$][\w$]*=loadedWasm\._(?:\.[\w$]+|\["[\w$]+"\])\)\(\.\.\./;
  config.plugins = config.plugins || [];
  config.plugins.push({
    apply(compiler) {
      const { Compilation, WebpackError } = compiler.webpack;
      compiler.hooks.thisCompilation.tap("SkikoNoTailCallCheck", (compilation) => {
        compilation.hooks.processAssets.tap(
          { name: "SkikoNoTailCallCheck", stage: Compilation.PROCESS_ASSETS_STAGE_ANALYSE },
          (assets) => {
            for (const name of Object.keys(assets)) {
              if (!name.endsWith(".js")) continue;
              const src = assets[name].source().toString();
              if (TAIL.test(src)) compilation.errors.push(new WebpackError(`skiko-no-tail-call: ${name}에 꼬리 호출 감싸개가 남았어요(Safari 27.2 흰 화면).`));
            }
          }
        );
      });
    },
  });
})();
