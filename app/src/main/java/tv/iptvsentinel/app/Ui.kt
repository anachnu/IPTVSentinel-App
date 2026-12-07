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

/** Left rail: jumps between sections in place of a menu screen. */
fun AppCompatActivity.wireRail(current: Int) {
    val targets = mapOf(
        R.id.railLive to LiveActivity::class.java,
        R.id.railSeries to SeriesActivity::class.java,
        R.id.railMovies to MoviesActivity::class.java,
        R.id.railSearch to SearchActivity::class.java,
        R.id.railSettings to SettingsActivity::class.java
    )
    for ((id, target) in targets) {
        val v = findViewById<android.view.View>(id) ?: continue
        if (id == current) {
            v.alpha = 1f
            v.setBackgroundColor(0xFF3A2B52.toInt())
        } else {
            v.alpha = 0.6f
        }
        v.setOnClickListener {
            if (id != current) startActivity(
                android.content.Intent(this, target)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            )
        }
    }
}

/** LEFT on any list row goes back — on a TV remote this is faster than scrolling to the row. */
fun leftIsBack(v: android.view.View, onBack: () -> Unit) {
    v.setOnKeyListener { _, keyCode, event ->
        if (event.action == android.view.KeyEvent.ACTION_DOWN &&
            keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT
        ) {
            onBack()
            true
        } else false
    }
}

/** Focusable "Back" row appended under a list — reachable with a TV remote d-pad. */
fun AppCompatActivity.addBackRow(list: android.widget.LinearLayout) {
    val v = layoutInflater.inflate(R.layout.item_channel, list, false)
    v.findViewById<android.widget.TextView>(R.id.txtTitle).text = "← " + getString(R.string.back)
    v.setOnClickListener { finish() }
    list.addView(v)
}
