# kotlinx.serialization: 직렬화 클래스의 serializer() 유지 (라이브러리에 규칙이 들어 있지만 명시)
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}

# WebRTC(io.github.webrtc-sdk:android): AAR에 R8 규칙이 없다. 네이티브(JNI)가 org.webrtc 클래스 · 메서드 · 필드를
# 이름으로 찾으므로 통째로 둔다(이름 바꾸기 · 지우기 금지). JNI 연결 도우미 org.jni_zero도 같이 —
# 빠지면 라이브러리를 읽는 순간(JNI_OnLoad) 앱이 죽는다(에뮬레이터에서 확인 2026-12-12).
-keep class org.webrtc.** { *; }
-keep class org.jni_zero.** { *; }
-dontwarn org.webrtc.**
-dontwarn org.jni_zero.**

# 구글 코드 스캐너(ML Kit): 등록기(ComponentRegistrar)를 이름 · 기본 생성자로 찾는다. 줄이면 「Could not instantiate
# …CommonComponentRegistrar」로 스캐너가 안 뜬다(에뮬레이터에서 확인 2026-12-12).
-keep class * implements com.google.firebase.components.ComponentRegistrar { *; }
-keep interface com.google.firebase.components.ComponentRegistrar { *; }
