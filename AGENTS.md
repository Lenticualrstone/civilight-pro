# 에이전트 지침 (앱 저장소)

이 저장소는 **앱 코드만** 둡니다. 작업 전 아래 문서를 먼저 읽으세요.

- 협업 지침: https://github.com/Lenticualrstone/civilight-pro-artifact/blob/main/AGENTS.md
- 범위: `docs/00-scope.md` · 아키텍처(모듈 경계): `docs/02-architecture.md` (artifact 저장소)

요약 규칙
1. 기능 추가·수정은 해당 모듈 안에서. 다른 모듈은 공개 API(`api` 패키지)로만 사용.
2. 테마·템플릿 같은 단순 추가는 코드가 아니라 플러그인 데이터 파일로.
3. 범위 밖 기능을 넣지 않는다. 아이디어는 artifact 저장소 `notes/improvement-notes.md`에.
4. 문서·시안·세션 기록·패치 노트는 artifact 저장소에 남긴다.
5. 이전 앱 저장소 `civilight`는 참고하지 않는다.
6. 공개 저장소: 이메일·로컬 경로·서명 키·토큰을 커밋하지 않는다.
