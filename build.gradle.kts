// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.kotlin.compose) apply false
  alias(libs.plugins.google.devtools.ksp) apply false
  alias(libs.plugins.secrets) apply false
  alias(libs.plugins.google.services) apply false
  alias(libs.plugins.kotlin.serialization) apply false
}

// Plugin classpath is resolved from the plugins {} block; pin patched transitives here
// so AGP's Bouncy Castle / jose4j / JDOM / commons-lang3 / httpclient alerts clear.
buildscript {
  repositories {
    google()
    mavenCentral()
  }
  dependencies {
    classpath(platform("org.bouncycastle:bc-jdk18on-bom:1.85"))
    classpath(platform("io.netty:netty-bom:4.1.137.Final"))
    constraints {
      classpath("org.bouncycastle:bcprov-jdk18on:1.85")
      classpath("org.bouncycastle:bcpkix-jdk18on:1.85")
      classpath("org.bouncycastle:bcutil-jdk18on:1.85")
      classpath("com.google.guava:guava:33.7.2-jre")
      classpath("org.bitbucket.b_c:jose4j:0.9.6")
      classpath("org.jdom:jdom2:2.0.6.1")
      classpath("org.apache.commons:commons-lang3:3.18.0")
      classpath("org.apache.httpcomponents:httpclient:4.5.14")
    }
  }
}

apply(from = "gradle/dependabot-overrides.gradle.kts")
