// PureJE 根构建配置：所有模块共享的公共配置（版本/插件/苛刻度）

plugins {
    java
    id("com.diffplug.spotless") version "8.12.0" apply false
    id("com.gradleup.shadow") version "9.6.1" apply false
}

allprojects {
    // 坐标单一持有：root 与 subprojects 同源（Gradle 的 group/version 不自动继承，
    // 此前根上一份 + subprojects 里一份各写各的，收敛于此一处）
    group = "com.kurobridge"
    version = "2.1.0"

    repositories {
        // Paper / Velocity API（compileOnly）
        maven("https://repo.papermc.io/repository/maven-public/")
        // Spigot / BungeeCord API（compileOnly）
        maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
        maven("https://oss.sonatype.org/content/repositories/snapshots/")
        mavenCentral()
    }
}

// 所有叶子模块统一的 Java 工具链、编译苛刻度与 Spotless
subprojects {
    // 分组容器模块（如 :plugins）不应用 java/spotless，避免产出空壳 jar
    if (childProjects.isNotEmpty()) return@subprojects

    apply(plugin = "java")
    apply(plugin = "com.diffplug.spotless")

    java {
        toolchain {
            languageVersion = JavaLanguageVersion.of(25)
        }
    }

    tasks.withType<JavaCompile>().configureEach {
        // 缺省 release 21：测试源集保持工具链现代语法；:core / :plugins:bukkit / :plugins:bungee 的
        // main 源集在各自 build.gradle.kts 覆盖为 release 8（universal 兼容：--release 8 同时是 Java 9+ SE API 误用的机器门禁）
        options.release = 21
        options.encoding = "UTF-8"
        options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
    }

    // Spotless(Palantir) 统一收敛于根构建
    configure<com.diffplug.gradle.spotless.SpotlessExtension> {
        java {
            palantirJavaFormat("2.71.0") // JDK 25 兼容：>=2.71.0 才能用新版 javac 内部 API（spotless#2625）
            target("src/**/*.java")
        }
    }
}

// 产物唯一化：根项目无源码，默认 jar 只会产出同名空壳（与 :plugins fat JAR 混淆）——禁用
tasks.jar { enabled = false }
