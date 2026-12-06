package tv.iptvsentinel.app

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class SplashActivity : AppCompatActivity() {
    // 12 extracted frames of the intro animation, 250 ms each = exactly 3 s
    private val frames = intArrayOf(
        R.drawable.frame_00, R.drawable.frame_01, R.drawable.frame_02, R.drawable.frame_03,
        R.drawable.frame_04, R.drawable.frame_05, R.drawable.frame_06, R.drawable.frame_07,
        R.drawable.frame_08, R.drawable.frame_09, R.drawable.frame_10, R.drawable.frame_11
    )
    private val handler = Handler(Looper.getMainLooper())
    private var idx = 0
    private var done = false

    private val next = object : Runnable {
        override fun run() {
            val iv = findViewById<ImageView>(R.id.imgSplash)
            iv.setImageResource(frames[idx])
            idx++
            if (idx < frames.size) handler.postDelayed(this, 250) else finishSplash()
        }
    }

    private fun finishSplash() {
        if (done) return
        done = true
        handler.removeCallbacksAndMessages(null)
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)
        findViewById<TextView>(R.id.txtVersion).text = "v" + BuildConfig.VERSION_NAME
        findViewById<android.view.View>(R.id.splashRoot).setOnClickListener { finishSplash() }
        handler.postDelayed(next, 250)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
