import com.android.build.api.dsl.ApplicationExtension
import com.cheeke.surfy.convention.AppBuildType
import com.cheeke.surfy.convention.Config
import com.cheeke.surfy.convention.configureKotlinAndroid
import com.cheeke.surfy.convention.libs
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.apply
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(receiver = target) {
            apply(plugin = "com.android.application")
            apply(plugin = "cheeke.kotlin.serialization")

            Config.init(rootDir = rootProject.projectDir)

            val gitHash = gitHashProvider()

            extensions.configure<ApplicationExtension> {
                compileSdk = Config.Application.Surfy.compileSdkVersion
                namespace = Config.Application.Surfy.applicationId

                buildFeatures {
                    buildConfig = true
                }

                registerSigningIfConfigured(
                    project = target,
                    signingName = Config.Application.Surfy.Sign.Release.NAME,
                    storeFileKey = Config.Application.Surfy.Sign.Release.STORE_FILE,
                    storePasswordKey = Config.Application.Surfy.Sign.Release.STORE_PASSWORD,
                    keyAliasKey = Config.Application.Surfy.Sign.Release.KEY_ALIAS,
                    keyPasswordKey = Config.Application.Surfy.Sign.Release.KEY_PASSWORD,
                )
                registerSigningIfConfigured(
                    project = target,
                    signingName = Config.Application.Surfy.Sign.Debug.NAME,
                    storeFileKey = Config.Application.Surfy.Sign.Debug.STORE_FILE,
                    storePasswordKey = Config.Application.Surfy.Sign.Debug.STORE_PASSWORD,
                    keyAliasKey = Config.Application.Surfy.Sign.Debug.KEY_ALIAS,
                    keyPasswordKey = Config.Application.Surfy.Sign.Debug.KEY_PASSWORD,
                )

                defaultConfig {
                    minSdk = Config.Application.Surfy.minSdkVersion
                    targetSdk = Config.Application.Surfy.targetSdkVersion
                    applicationId = Config.Application.Surfy.applicationId
                    versionName = Config.Application.Surfy.versionName
                    versionCode = Config.Application.Surfy.versionCode
                    testInstrumentationRunner = Config.ApplicationSetting.SURFY_TEST_INSTRUMENTATION_RUNNER
                }

                buildTypes {
                    debug {
                        applicationIdSuffix = AppBuildType.DEBUG.applicationIdSuffix
                        isMinifyEnabled = false
                        isDebuggable = true
                        isJniDebuggable = true
                        buildConfigField(type = "String", name = "GIT_HASH", value = "\"$gitHash\"",)
                        manifestPlaceholders["appName"] = "${Config.Application.Surfy.appName}-debug"
                        signingConfigs.findByName(Config.Application.Surfy.Sign.Debug.NAME)
                            ?.let { debugSigning -> signingConfig = debugSigning }
                    }
                    release {
                        applicationIdSuffix = AppBuildType.RELEASE.applicationIdSuffix
                        isMinifyEnabled = true
                        isShrinkResources = true
                        isDebuggable = false
                        isJniDebuggable = false
                        proguardFiles(
                            getDefaultProguardFile(Config.ApplicationSetting.DEFAULT_PROGUARD_FILE),
                            Config.ApplicationSetting.PROGUARD_FILE,
                        )
                        buildConfigField(
                            type = "String",
                            name = "GIT_HASH",
                            value = gitHash,
                        )
                        manifestPlaceholders["appName"] = Config.Application.Surfy.appName
                        signingConfigs.findByName(Config.Application.Surfy.Sign.Release.NAME)
                            ?.let { releaseSigning -> signingConfig = releaseSigning }
                    }
                    create("benchmark") {
                        initWith(buildTypes.getByName("release"))
                        signingConfig = signingConfigs.getByName("debug")
                        matchingFallbacks += listOf("release")
                        isDebuggable = false
                        manifestPlaceholders["appName"] = "${Config.Application.Surfy.appName}-Benchmark"
                    }
                }

                configureKotlinAndroid(commonExtensions = this)
            }

            dependencies {
                "testImplementation"(project(":core:testing"))
                "implementation"(dependency = libs.findLibrary("androidx.compose.material3.icons").get())
                "implementation"(dependency = libs.findLibrary("androidx.core.ktx").get())
                "implementation"(dependency = libs.findLibrary("androidx.appcompat").get())
                "testImplementation"(dependency = libs.findLibrary("junit").get())
                "androidTestImplementation"(dependency = libs.findLibrary("androidx.junit").get())
                "androidTestImplementation"(dependency = libs.findLibrary("androidx.espresso.core").get())
            }
        }
    }
}

private fun Project.gitHashProvider(): String = provider {
    runCatching {
        providers.exec {
            commandLine("git", "rev-parse", "--short", "HEAD")
        }.standardOutput.asText.get().trim()
    }.getOrNull().orEmpty().ifEmpty { "unknown" }
}.get()

private fun ApplicationExtension.registerSigningIfConfigured(
    project: Project,
    signingName: String,
    storeFileKey: String,
    storePasswordKey: String,
    keyAliasKey: String,
    keyPasswordKey: String,
) {
    val storeFilePath = Config.getPropOrNull(propertyKey = storeFileKey)
    val storePasswordValue = Config.getPropOrNull(propertyKey = storePasswordKey)
    val keyAliasValue = Config.getPropOrNull(propertyKey = keyAliasKey)
    val keyPasswordValue = Config.getPropOrNull(propertyKey = keyPasswordKey)

    if (storeFilePath == null || storePasswordValue == null || keyAliasValue == null || keyPasswordValue == null) {
        project.logger.warn("Signing config '$signingName' skipped: missing properties")
        return
    }

    signingConfigs.register(signingName) {
        storeFile = project.file(storeFilePath)
        storePassword = storePasswordValue
        keyAlias = keyAliasValue
        keyPassword = keyPasswordValue
    }
}