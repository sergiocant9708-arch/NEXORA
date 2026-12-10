plugins { id("org.jetbrains.kotlin.jvm") }
kotlin { jvmToolchain(17) }
dependencies {
    // Shared math and scene primitives; Android lifecycle stays in :app.
    api("com.badlogicgames.gdx:gdx:1.13.1")
    testImplementation("junit:junit:4.13.2")
}
