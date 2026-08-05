import org.gradle.api.tasks.bundling.Zip

plugins {
    id("dev.kikugie.stonecutter")
    id("me.modmuss50.mod-publish-plugin") version "0.8.4" apply false
}
stonecutter active "1.21.11"

stonecutter.tasks {
    order("publishMods")
}

val collectReleaseJars by tasks.registering(Sync::class) {
    group = "build"
    description = "Collects all built release jars into build/release-jars."
    into(layout.buildDirectory.dir("release-jars"))
}

gradle.projectsEvaluated {
    val versionProjects = subprojects.filter { !it.path.startsWith(":folia") && it.findProperty("minecraft_version") != null }
    val foliaProject = findProject(":folia")
    val foliaVersionProjects = foliaProject?.subprojects.orEmpty()

    collectReleaseJars.configure {
        versionProjects.forEach { versionProject ->
            val releaseJar = if (versionProject.findProperty("minecraft_version")
                    ?.toString()
                    ?.substringBefore('.')
                    ?.toIntOrNull()
                    ?.let { it >= 26 } == true
            ) {
                versionProject.tasks.named("jar")
            } else {
                versionProject.tasks.named("remapJar")
            }

            dependsOn(releaseJar)
            from(releaseJar.map { it.outputs.files }) {
                include("*.jar")
                exclude("*-sources.jar", "*-dev.jar", "*-all.jar")
            }
        }

        foliaVersionProjects.forEach { versionProject ->
            versionProject.tasks.findByName("shadowJar")?.let { shadowJar ->
                dependsOn(shadowJar)
                from(shadowJar.outputs.files) {
                    include("*.jar")
                    exclude("*-sources.jar", "*-dev.jar", "*-all.jar")
                }
            }
        }
    }

    val packageFabricRelease by tasks.registering(Zip::class) {
        group = "build"
        description = "Packages all Fabric release jars into build/release-jars/heos-fabric.zip."
        dependsOn(collectReleaseJars)
        destinationDirectory.set(layout.buildDirectory.dir("release-jars"))
        archiveBaseName.set("heos-fabric")
        archiveVersion.set("")
        from(layout.buildDirectory.dir("release-jars")) {
            include("heos-fabric-*.jar")
        }
    }

    val packageFoliaRelease by tasks.registering(Zip::class) {
        group = "build"
        description = "Packages all Folia release jars into build/release-jars/heos-folia.zip."
        dependsOn(collectReleaseJars)
        destinationDirectory.set(layout.buildDirectory.dir("release-jars"))
        archiveBaseName.set("heos-folia")
        archiveVersion.set("")
        from(layout.buildDirectory.dir("release-jars")) {
            include("heos-folia-*.jar")
        }
    }

    // An unqualified `build`/`assemble` selects every version project.  Only in
    // that complete-build invocation do we refresh the shared release bundles.
    val isCompleteBuild = gradle.startParameter.taskNames.any { taskName ->
        taskName == "build" || taskName == "assemble"
    }
    if (isCompleteBuild) {
        allprojects {
            tasks.matching { it.name == "assemble" || it.name == "build" }.configureEach {
                finalizedBy(collectReleaseJars, packageFabricRelease, packageFoliaRelease)
            }
        }
    }

}
