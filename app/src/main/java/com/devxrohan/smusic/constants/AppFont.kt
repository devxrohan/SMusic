package com.devxrohan.smusic.constants

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.res.ResourcesCompat
import com.devxrohan.smusic.R

enum class AppFont(val title: String, val key: String) {
    SYSTEM("System Default", "system"),
    LINOTTE("Linotte", "linotte"),
    POPPINS("Poppins", "poppins"),
    APPLE("Apple", "apple"),
    ANYBODY("Anybody", "anybody"),
    MONOSPACE("Monospace", "monospace"),
    GOTHAM("Gotham", "gotham"),
    BADDIE("Baddie", "baddie");

    fun getFontFamily(): FontFamily {
        return when (this) {
            SYSTEM -> FontFamily.Default
            LINOTTE -> FontFamily(Font(R.font.linotte))
            POPPINS -> FontFamily(
                Font(R.font.poppins_regular, FontWeight.Normal),
                Font(R.font.poppins_medium, FontWeight.Medium),
                Font(R.font.poppins_bold, FontWeight.Bold)
            )
            APPLE -> FontFamily(
                Font(R.font.sf_pro_display_regular, FontWeight.Normal),
                Font(R.font.sf_pro_display_medium, FontWeight.Medium),
                Font(R.font.sf_pro_display_semibold, FontWeight.SemiBold),
                Font(R.font.sf_pro_display_bold, FontWeight.Bold),
                Font(R.font.sf_pro_display_heavy, FontWeight.ExtraBold)
            )
            ANYBODY -> FontFamily(Font(R.font.anybody))
            MONOSPACE -> FontFamily.Monospace
            GOTHAM -> FontFamily(
                Font(R.font.gotham_light, FontWeight.Light),
                Font(R.font.gotham_regular, FontWeight.Normal),
                Font(R.font.gotham_regular, FontWeight.Medium),
                Font(R.font.gotham_medium, FontWeight.SemiBold),
                Font(R.font.gotham_bold, FontWeight.Bold),
                Font(R.font.gotham_bold, FontWeight.ExtraBold),
                Font(R.font.gotham_bold, FontWeight.Black),
                Font(R.font.gotham_italic, FontWeight.Normal, androidx.compose.ui.text.font.FontStyle.Italic)
            )
            BADDIE -> FontFamily(Font(R.font.pacifico_regular))
        }
    }

    /** Returns a Canvas-compatible Typeface matching the Compose font selection. */
    fun getTypeface(context: Context, bold: Boolean = true): Typeface {
        val resId = when (this) {
            SYSTEM -> null
            LINOTTE -> R.font.linotte
            POPPINS -> if (bold) R.font.poppins_bold else R.font.poppins_regular
            APPLE -> if (bold) R.font.sf_pro_display_heavy else R.font.sf_pro_display_regular
            ANYBODY -> R.font.anybody
            MONOSPACE -> return Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL)
            GOTHAM -> if (bold) R.font.gotham_bold else R.font.gotham_regular
            BADDIE -> R.font.pacifico_regular
        }
        val loaded = resId?.let { runCatching { ResourcesCompat.getFont(context, it) }.getOrNull() }
        return loaded ?: if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    companion object {
        fun fromKey(key: String?): AppFont {
            return entries.find { it.key == key } ?: when (key) {
                "cursive", "great_vibes" -> BADDIE
                "sans_serif" -> SYSTEM
                else -> APPLE
            }
        }
    }
}
