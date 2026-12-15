plugins {
    id("uxm.java") apply false
}

allprojects {
    group = "com.uxplima"
    version = providers.gradleProperty("projectVersion").get()
}
