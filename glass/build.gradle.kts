plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("maven-publish")
}

// JitPack 多模块坐标：com.github.<user>.<repo>:<module>:<tag>
group = "com.github.wjx2951874.DemuGlass"
version = "1.0.1"

android {
    namespace = "com.demu.glass"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

dependencies {
    implementation("androidx.compose.ui:ui:1.7.5")
    implementation("androidx.compose.foundation:foundation:1.7.5")
    implementation("androidx.activity:activity-compose:1.9.3")
}

/**
 * JitPack 发布配置。
 *
 * JitPack 构建后会去 ~/.m2 里找 pom.xml，所以 jitpack.yml 的 install 用 publishToMavenLocal，
 * 而不是单纯 assembleRelease。
 */
publishing {
    publications {
        create<MavenPublication>("release") {
            artifactId = "glass"
            afterEvaluate { from(components["release"]) }
            pom {
                name.set("DemuGlass")
                description.set("自研柔光玻璃 Compose 控件库（AGSL 折射 + 低版本兜底）")
                url.set("https://github.com/wjx2951874/DemuGlass")
                licenses {
                    license {
                        name.set("The Apache License, Version 2.0")
                        url.set("http://www.apache.org/licenses/LICENSE-2.0.txt")
                    }
                }
                developers {
                    developer {
                        id.set("wjx2951874")
                        name.set("wjx2951874")
                    }
                }
                scm {
                    url.set("https://github.com/wjx2951874/DemuGlass")
                    connection.set("scm:git:git://github.com/wjx2951874/DemuGlass.git")
                }
            }
        }
    }
}
