import korlibs.korge.gradle.*

plugins {
    alias(libs.plugins.korge)
}

korge {
    id = "yio.tro.antiyoy.kmp"
    name = "Antiyoy"
    title = "Antiyoy"

    targetJvm()
    targetJs()
    targetWasm()
    // Android/iOS: enable when the SDKs are available on the build machine
    // targetAndroid()
    // targetIos()
}

dependencies {
    add("commonMainApi", project(":core"))
}

// Our own index.html (mobile meta tags, no browser zoom) for every web distribution.
// The KorGE Wasm distribution ships without one at all; the page loads antiyoy.js either way.
afterEvaluate {
    mapOf(
        "wasmJsBrowserDistribution" to "dist/wasmJs/productionExecutable",
        "jsBrowserDistribution" to "dist/js/productionExecutable",
        "jsBrowserDevelopmentExecutableDistribution" to "dist/js/developmentExecutable",
    ).forEach { (task, dir) ->
        tasks.findByName(task)?.doLast {
            copy {
                from(file("web"))
                into(layout.buildDirectory.dir(dir))
            }
        }
    }
}
