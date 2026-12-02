plugins { kotlin("jvm") }
kotlin { jvmToolchain(17) }
dependencies { testImplementation("junit:junit:4.13.2") }

val sourceAssets = rootProject.layout.projectDirectory.dir("app/src/main/assets/corpus")
tasks.test {
    inputs.dir(sourceAssets)
    systemProperty("erthi.sourceAssets", sourceAssets.asFile.absolutePath)
}
