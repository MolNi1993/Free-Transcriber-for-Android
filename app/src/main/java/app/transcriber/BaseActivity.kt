package app.transcriber

import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/**
 * Applies the chosen UI language to every screen, draws edge to edge (required from
 * Android 15 on) and keeps the content clear of the system bars.
 */
abstract class BaseActivity : AppCompatActivity() {

    private var createdWith: UiLanguage? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Lang.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        createdWith = Lang.current(this)
    }

    override fun onResume() {
        super.onResume()
        // The language was changed on another screen: rebuild this one.
        if (createdWith != null && createdWith != Lang.current(this)) recreate()
    }

    /** Pads [root] by the system bar, cutout and keyboard insets. */
    protected fun applyInsets(root: View) {
        val l = root.paddingLeft; val t = root.paddingTop; val r = root.paddingRight; val b = root.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime()
            )
            v.updatePadding(left = l + bars.left, top = t + bars.top, right = r + bars.right, bottom = b + bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
        (root as? ViewGroup)?.let { ViewCompat.requestApplyInsets(it) }
    }
}
