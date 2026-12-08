# kotlinx.serialization: 직렬화 클래스의 serializer() 유지 (라이브러리에 규칙이 들어 있지만 명시)
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
