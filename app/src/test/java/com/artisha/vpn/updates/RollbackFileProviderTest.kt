package com.artisha.vpn.updates

import android.content.Context
import android.content.res.XmlResourceParser
import androidx.test.core.app.ApplicationProvider
import com.artisha.vpn.R
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/**
 * Regression for "Не удалось открыть установщик Android" on the rollback flow.
 * Android's FileProvider config must expose filesDir/rollbacks (where rollback APKs are downloaded)
 * as well as filesDir/updates. Before the fix only updates/ was configured, so FileProvider threw
 * IllegalArgumentException and the package installer never opened.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RollbackFileProviderTest {
    @Test
    fun fileProviderConfigExposesBothRollbackAndUpdateDirectories() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val parser: XmlResourceParser = context.resources.getXml(R.xml.update_file_paths)
        val paths = linkedMapOf<String, String>()
        try {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && (parser.name == "files-path" || parser.name == "cache-path" || parser.name == "external-files-path")) {
                    val name = parser.getAttributeValue(null, "name") ?: ""
                    val path = parser.getAttributeValue(null, "path") ?: ""
                    paths[name] = path
                }
                event = parser.next()
            }
        } finally {
            parser.close()
        }
        assertTrue("updates directory must be exposed: $paths", paths["updates"] == "updates/")
        assertTrue("rollbacks directory must be exposed: $paths", paths["rollbacks"] == "rollbacks/")
    }
}
