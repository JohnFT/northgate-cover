// CI only (.github/workflows/ci.yml, --init-script): resolve dependencies from
// Google's mirror of Maven Central first. Maven Central rate-limits GitHub
// runners (HTTP 429); it stays as the fallback, declared by each build after
// this one (init scripts run before the build scripts).
allprojects {
    repositories {
        maven {
            name = "MavenCentralGoogleMirror"
            url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
        }
    }
}
