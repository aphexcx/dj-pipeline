plugins {
    java
    application
    kotlin("jvm") version "2.4.21"
    kotlin("plugin.serialization") version "2.4.21"
}

group = "cx.aphex"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
    maven(url = "https://s01.oss.sonatype.org/content/repositories/releases/")
}

dependencies {
    implementation("org.jetbrains.kotlin:kotlin-stdlib-jdk8:2.4.21")
    testImplementation("junit:junit:4.13.2")

    implementation("com.ealva:ealvatag:0.4.6")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("io.github.pdvrieze.xmlutil:core-jvm:1.0.2.1")
    implementation("io.github.pdvrieze.xmlutil:serialization-jvm:1.0.2.1")
}

application {
    mainClass.set("cx.aphex.dj_pipeline.MainKt")
}
