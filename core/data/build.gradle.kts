plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
}
android { namespace = "app.civilight.pro.core.data" }
dependencies {
    api(project(":core:model"))
    api(project(":core:format"))
    implementation(project(":core:plugin"))
    api(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.palette)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
}
