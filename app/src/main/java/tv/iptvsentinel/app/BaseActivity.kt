package tv.iptvsentinel.app

import android.os.Bundle
import android.view.MenuItem
import androidx.appcompat.app.AppCompatActivity

/**
 * Every screen except the launcher: shows the up arrow and makes it (and the
 * hardware BACK key) return to the previous screen.
 */
open class BaseActivity : AppCompatActivity() {
    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        enableUp()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        if (isUp(item)) onUp() else super.onOptionsItemSelected(item)
}
