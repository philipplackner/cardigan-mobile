plugins {
    alias(libs.plugins.convention.cmp.library)
    alias(libs.plugins.convention.kover)
    alias(libs.plugins.convention.mutation)
    alias(libs.plugins.convention.detekt)
    alias(libs.plugins.convention.ktlint)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.domain)
        }
        commonTest.dependencies {
            implementation(libs.compose.uiTest)
        }
    }
}
