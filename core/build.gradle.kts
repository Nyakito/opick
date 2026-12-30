plugins { id("org.jetbrains.kotlin.jvm") }

// Plain Kotlin: the app's logic, with no Android, so it runs and is tested on any computer.
dependencies { testImplementation(kotlin("test")) }

java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
tasks.test {
    useJUnitPlatform()
    testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
