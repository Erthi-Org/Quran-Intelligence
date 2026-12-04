plugins { kotlin("jvm") }
kotlin { jvmToolchain(17) }
dependencies { testImplementation("junit:junit:4.13.2") }

val sourceAssets = rootProject.layout.projectDirectory.dir("app/src/main/assets/corpus")
val studyAssets = rootProject.layout.projectDirectory.dir("app/src/main/assets/study")
tasks.test {
    inputs.dir(studyAssets)
    systemProperty("erthi.studyAssets", studyAssets.asFile.absolutePath)
    inputs.dir(sourceAssets)
    systemProperty("erthi.sourceAssets", sourceAssets.asFile.absolutePath)
}
