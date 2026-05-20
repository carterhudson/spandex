plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.maven.publish)
    signing
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    api(libs.opentelemetry.api)
    api(libs.opentelemetry.extension.kotlin)
    api(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
    testImplementation(libs.assertk.jvm)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.opentelemetry.sdk.testing)
}

signing {
    useGpgCmd()
}

mavenPublishing {
    publishToMavenCentral()
    signAllPublications()

    coordinates(
        groupId = "io.github.carterhudson",
        artifactId = "spandex",
        version = "0.1.0",
    )

    pom {
        name.set("spandex")
        description.set("A Kotlin DSL for OpenTelemetry tracing.")
        url.set("https://github.com/carterhudson/spandex")
        inceptionYear.set("2026")

        licenses {
            license {
                name.set("The Apache License, Version 2.0")
                url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
            }
        }

        developers {
            developer {
                id.set("carterhudson")
                name.set("Carter Hudson")
                url.set("https://github.com/carterhudson")
            }
        }

        scm {
            url.set("https://github.com/carterhudson/spandex")
            connection.set("scm:git:git://github.com/carterhudson/spandex.git")
            developerConnection.set("scm:git:ssh://git@github.com/carterhudson/spandex.git")
        }
    }
}
