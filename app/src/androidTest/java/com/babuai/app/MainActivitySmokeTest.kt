package com.babuai.app

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.core.app.ActivityScenario
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {
    @Test
    fun launchesAndShowsCoreAgents() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val labels = mutableListOf<String>()
                fun collect(view: View) {
                    if (view is TextView) labels += view.text?.toString().orEmpty()
                    if (view is ViewGroup) {
                        for (index in 0 until view.childCount) collect(view.getChildAt(index))
                    }
                }
                collect(activity.window.decorView)
                assertTrue("BABU NEXA AI title should be visible", labels.any { it.contains("BABU NEXA AI") })
                assertTrue("Master AI should be available", labels.any { it.contains("BABU MASTER AI") })
                assertTrue("App Builder should be available", labels.any { it.contains("App Builder") })
                assertTrue("Study Tutor should be available", labels.any { it.contains("Study Tutor") })
                assertTrue("Security Monitor should be available", labels.any { it.contains("Security Monitor") })
            }
        }
    }
}
