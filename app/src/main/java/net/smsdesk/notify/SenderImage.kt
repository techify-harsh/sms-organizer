package net.smsdesk.notify

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.core.content.ContextCompat
import net.smsdesk.R
import net.smsdesk.data.sms.SenderNormalizer
import net.smsdesk.domain.ContactResolver
import net.smsdesk.domain.SenderTrust
import net.smsdesk.ui.AppIcon

/**
 * The picture beside a sender, in its notification and at the top of its chat (Harsh, 29 Oct):
 * - a saved contact: their photo, or their initial on brand teal when the contact has no photo;
 * - an OTP, and anyone who is not a contact: the SMS Desk logo, as chosen in Settings › Logo;
 * - a sender flagged amber or red: a warning, never the logo, so a fake bank SMS does not look vouched for by the app.
 *
 * Samsung draws the notification's left circle itself from the monochrome small icon; this picture is the one inside
 * the notification, where the original showed a contact's photo.
 */
object SenderImage {
    enum class Kind { PHOTO, INITIAL, LOGO, WARNING_AMBER, WARNING_RED }

    data class Choice(val kind: Kind, val photo: Bitmap? = null, val initial: String? = null)

    private const val TEAL = 0xFF0B6468.toInt()
    private const val RED = 0xFFB42323.toInt()
    private const val AMBER = 0xFF8F5200.toInt()

    fun choose(family: String, displayName: String, trust: SenderTrust.Level, otp: Boolean, contacts: ContactResolver): Choice {
        if (trust == SenderTrust.Level.RED) return Choice(Kind.WARNING_RED)
        if (trust == SenderTrust.Level.AMBER) return Choice(Kind.WARNING_AMBER)
        if (otp) return Choice(Kind.LOGO)
        val sender = SenderNormalizer.normalize(family)
        if (sender.isPhone && !SenderNormalizer.isGroup(family) && contacts.lookupName(sender.family) != null) {
            contacts.photo(sender.family)?.let { return Choice(Kind.PHOTO, photo = it) }
            val letter = displayName.firstOrNull { it.isLetter() }?.uppercaseChar()?.toString()
            if (letter != null) return Choice(Kind.INITIAL, initial = letter)
        }
        return Choice(Kind.LOGO)
    }

    /** A round bitmap [size] pixels across. */
    fun bitmap(context: Context, choice: Choice, size: Int): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val circle = Path().apply { addCircle(size / 2f, size / 2f, size / 2f, Path.Direction.CW) }
        when (choice.kind) {
            Kind.PHOTO -> {
                val src = choice.photo!!
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                        val scale = size.toFloat() / minOf(src.width, src.height)
                        setLocalMatrix(android.graphics.Matrix().apply {
                            setScale(scale, scale)
                            postTranslate((size - src.width * scale) / 2f, (size - src.height * scale) / 2f)
                        })
                    }
                }
                canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
            }
            Kind.LOGO -> {
                canvas.clipPath(circle)
                val icon = ContextCompat.getDrawable(context, if (AppIcon.current(context) == AppIcon.MONO) R.mipmap.ic_launcher_mono else R.mipmap.ic_launcher)
                if (icon is AdaptiveIconDrawable) {
                    // The layers are 108 units with the visible 72 in the middle: draw them a quarter larger each side.
                    val pad = size / 4
                    val bounds = Rect(-pad, -pad, size + pad, size + pad)
                    icon.background?.apply { setBounds(bounds); draw(canvas) }
                    icon.foreground?.apply { setBounds(bounds); draw(canvas) }
                } else {
                    icon?.apply { setBounds(0, 0, size, size); draw(canvas) }
                }
            }
            Kind.INITIAL -> {
                canvas.drawCircle(size / 2f, size / 2f, size / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEAL })
                centred(canvas, choice.initial ?: "?", size)
            }
            Kind.WARNING_AMBER, Kind.WARNING_RED -> {
                val fill = if (choice.kind == Kind.WARNING_RED) RED else AMBER
                canvas.drawCircle(size / 2f, size / 2f, size / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fill })
                centred(canvas, "!", size)
            }
        }
        return out
    }

    private fun centred(canvas: Canvas, text: String, size: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = size * 0.48f; typeface = Typeface.DEFAULT_BOLD
        }
        val y = size / 2f - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(text, size / 2f, y, paint)
    }
}
