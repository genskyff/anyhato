package dev.rin.simhato

import androidx.annotation.StringRes
import androidx.test.platform.app.InstrumentationRegistry

internal fun resource(@StringRes id: Int, vararg args: Any): String =
    InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)
