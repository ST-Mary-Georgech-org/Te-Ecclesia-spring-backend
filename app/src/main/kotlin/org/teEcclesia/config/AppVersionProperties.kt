package org.teEcclesia.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.stereotype.Component

@ConfigurationProperties(prefix = "app.version")
@Component
class AppVersionProperties {
    var adults: VersionTarget = VersionTarget()
    var kids: VersionTarget = VersionTarget()

    fun minVersionFor(appType: AppType): String {
        return when (appType) {
            AppType.ADULTS -> adults.min
            AppType.KIDS -> kids.min
        }
    }
}
