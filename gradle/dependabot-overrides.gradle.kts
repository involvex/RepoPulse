// Patched versions for Dependabot alerts on AGP / UTP / Robolectric transitives.
// Keep these pins until upstream plugins ship versions at or above the GHSA fixes:
// Netty GHSA-c4c3-7fpv-j4q5 (and older Netty advisories) -> 4.1.137.Final
// Bouncy Castle GHSA-9pwp-9qqc-pr26 / GHSA-cggx-vw4r-j93f / GHSA-qp49-qgx5-5m26 -> 1.85
// Guava GHSA-xxph-c9ww-hj94 -> 33.7.2
// jose4j GHSA-3677-xxcr-wjqv -> 0.9.6
// JDOM GHSA-2363-cqg2-863c -> 2.0.6.1
// commons-lang3 GHSA-j288-q9x7-2f5v -> 3.18.0
// httpclient GHSA-7r82-7xv7-xcpj -> 4.5.14

buildscript {
  configurations.matching { it.name == "classpath" }.configureEach {
    resolutionStrategy.eachDependency {
      val group = requested.group
      val name = requested.name
      when {
        group == "io.netty" &&
          name.startsWith("netty-") &&
          !name.startsWith("netty-tcnative") -> {
          useVersion("4.1.137.Final")
          because("Dependabot Netty advisories, including GHSA-c4c3-7fpv-j4q5")
        }
        group == "org.bouncycastle" && name.endsWith("-jdk18on") -> {
          useVersion("1.85")
          because("Dependabot Bouncy Castle advisories, including GHSA-9pwp-9qqc-pr26")
        }
        group == "com.google.guava" && name == "guava" -> {
          val flavour =
            if (requested.version?.contains("android") == true) "android" else "jre"
          useVersion("33.7.2-$flavour")
          because("GHSA-xxph-c9ww-hj94")
        }
        group == "org.bitbucket.b_c" && name == "jose4j" -> {
          useVersion("0.9.6")
          because("GHSA-3677-xxcr-wjqv")
        }
        group == "org.jdom" && name == "jdom2" -> {
          useVersion("2.0.6.1")
          because("GHSA-2363-cqg2-863c")
        }
        group == "org.apache.commons" && name == "commons-lang3" -> {
          useVersion("3.18.0")
          because("GHSA-j288-q9x7-2f5v")
        }
        group == "org.apache.httpcomponents" && name == "httpclient" -> {
          useVersion("4.5.14")
          because("GHSA-7r82-7xv7-xcpj")
        }
      }
    }
  }
}

configurations.configureEach {
  resolutionStrategy.eachDependency {
    val group = requested.group
    val name = requested.name
    when {
      group == "io.netty" &&
        name.startsWith("netty-") &&
        !name.startsWith("netty-tcnative") -> {
        useVersion("4.1.137.Final")
        because("Dependabot Netty advisories, including GHSA-c4c3-7fpv-j4q5")
      }
      group == "org.bouncycastle" && name.endsWith("-jdk18on") -> {
        useVersion("1.85")
        because("Dependabot Bouncy Castle advisories, including GHSA-9pwp-9qqc-pr26")
      }
      group == "com.google.guava" && name == "guava" -> {
        val flavour =
          if (requested.version?.contains("android") == true) "android" else "jre"
        useVersion("33.7.2-$flavour")
        because("GHSA-xxph-c9ww-hj94")
      }
      group == "org.bitbucket.b_c" && name == "jose4j" -> {
        useVersion("0.9.6")
        because("GHSA-3677-xxcr-wjqv")
      }
      group == "org.jdom" && name == "jdom2" -> {
        useVersion("2.0.6.1")
        because("GHSA-2363-cqg2-863c")
      }
      group == "org.apache.commons" && name == "commons-lang3" -> {
        useVersion("3.18.0")
        because("GHSA-j288-q9x7-2f5v")
      }
      group == "org.apache.httpcomponents" && name == "httpclient" -> {
        useVersion("4.5.14")
        because("GHSA-7r82-7xv7-xcpj")
      }
    }
  }
}
