package com.anas.datmatcher

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

import org.robolectric.Robolectric
import com.anas.datmatcher.data.database.AppDatabase

import kotlinx.coroutines.runBlocking

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertNotNull(appName)
    assertTrue(appName.isNotBlank())
  }

  @Test
  fun `open database and test DAOs`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = AppDatabase.getInstance(context)
    val wb = db.workbookDao().getWorkbookById(999L)
    org.junit.Assert.assertNull(wb)
  }

  @Test
  fun `launch MainActivity without crash`() {
    val controller = Robolectric.buildActivity(MainActivity::class.java)
    controller.create().start().resume().visible()
    val activity = controller.get()
    assertNotNull(activity)
  }
}

