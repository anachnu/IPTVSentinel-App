package tv.iptvsentinel.app

import android.view.MenuItem
import androidx.appcompat.app.AppCompatActivity

/** Up arrow in the action bar for every screen except the launcher; BACK keeps working too. */
fun AppCompatActivity.enableUp() {
    supportActionBar?.apply {
        setDisplayHomeAsUpEnabled(true)
        setHomeButtonEnabled(true)
    }
}

/** Wire into onOptionsItemSelected: returns true when the up arrow was pressed. */
fun AppCompatActivity.isUp(item: MenuItem?): Boolean = item?.itemId == android.R.id.home

fun AppCompatActivity.onUp(): Boolean {
    finish()
    return true
}
