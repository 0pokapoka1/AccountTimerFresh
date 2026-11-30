package vn.accounttimer.app

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private data class AccountItem(
    val id: Long,
    var name: String,
    var avatar: String,
    var expiry: Long
)

class MainActivity : Activity() {
    private val accounts = mutableListOf<AccountItem>()
    private lateinit var list: LinearLayout
    private lateinit var summary: TextView
    private val prefs by lazy { getSharedPreferences("account_timer", MODE_PRIVATE) }
    private val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
    private var dragView: View? = null
    private var dragStartY = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadAccounts()
        buildScreen()
    }

    override fun onResume() {
        super.onResume()
        if (::list.isInitialized) renderRows()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun buildScreen() {
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(8))
            setBackgroundColor(Color.rgb(247, 248, 252))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "Account Timer"
            textSize = 22f
            setTextColor(Color.rgb(30, 36, 50))
            typeface = Typeface.DEFAULT_BOLD
        }
        header.addView(title, LinearLayout.LayoutParams(0, dp(48), 1f))
        val add = Button(this).apply {
            text = "+ Thêm"
            setOnClickListener { addAccount() }
        }
        header.addView(add)
        outer.addView(header)

        summary = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.DKGRAY)
            setPadding(0, dp(2), 0, dp(8))
        }
        outer.addView(summary)

        val hint = TextView(this).apply {
            text = "Nhấn ★ để đặt mốc hồi sau 24 giờ • Giữ và kéo dòng để sắp xếp"
            textSize = 11f
            setTextColor(Color.GRAY)
            setPadding(0, 0, 0, dp(8))
        }
        outer.addView(hint)

        val scroll = ScrollView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        outer.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(outer)
        renderRows()
    }

    private fun renderRows() {
        if (!::list.isInitialized) return
        list.removeAllViews()
        val now = System.currentTimeMillis()
        val ready = accounts.count { now >= it.expiry + DAY }
        summary.text = "${accounts.size} tài khoản  •  $ready đã hồi"
        accounts.forEach { item ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(7), dp(5), dp(5), dp(5))
                background = rounded(Color.WHITE, 12)
                elevation = dp(1).toFloat()
            }
            val avatar = TextView(this).apply {
                text = item.avatar
                textSize = 21f
                gravity = Gravity.CENTER
                setOnClickListener { chooseAvatar(item) }
            }
            row.addView(avatar, LinearLayout.LayoutParams(dp(38), dp(42)))

            val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val name = TextView(this).apply {
                text = item.name
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.rgb(35, 40, 52))
                maxLines = 1
            }
            val status = TextView(this).apply {
                text = statusText(item, now)
                textSize = 10.5f
                setTextColor(if (now >= item.expiry + DAY) Color.rgb(25, 145, 90) else Color.rgb(105, 111, 125))
                maxLines = 1
            }
            details.addView(name)
            details.addView(status)
            row.addView(details, LinearLayout.LayoutParams(0, dp(42), 1f))

            val star = smallButton("★") {
                item.expiry = System.currentTimeMillis() + DAY
                saveAccounts(); renderRows()
            }
            star.setTextColor(Color.rgb(225, 160, 25))
            row.addView(star)
            row.addView(smallButton("⏱") { editExpiry(item) })
            row.addView(smallButton("✎") { rename(item) })
            row.addView(smallButton("×") { delete(item) })

            row.setOnLongClickListener {
                dragView = row
                dragStartY = row.y
                row.alpha = 0.65f
                true
            }
            row.setOnTouchListener { v, event ->
                if (dragView !== row) return@setOnTouchListener false
                when (event.action) {
                    MotionEvent.ACTION_MOVE -> {
                        val parent = list
                        val targetY = event.rawY - dp(25)
                        val currentIndex = parent.indexOfChild(row)
                        var targetIndex = currentIndex
                        for (i in 0 until parent.childCount) {
                            val child = parent.getChildAt(i)
                            if (child !== row && targetY > child.y && targetY < child.y + child.height) {
                                targetIndex = i
                                break
                            }
                        }
                        if (targetIndex != currentIndex && targetIndex >= 0) {
                            accounts.add(targetIndex, accounts.removeAt(currentIndex))
                            parent.removeView(row)
                            parent.addView(row, targetIndex)
                            saveAccounts()
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        row.alpha = 1f
                        dragView = null
                        renderRows()
                        true
                    }
                    else -> true
                }
            }

            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54)
            ).apply { bottomMargin = dp(6) }
            list.addView(row, lp)
        }
    }

    private fun statusText(a: AccountItem, now: Long): String {
        return when {
            now >= a.expiry + DAY -> "ĐÃ HỒI  •  ${dateFormat.format(Date(a.expiry))}"
            now < a.expiry -> "Chưa hồi  •  còn ${duration(a.expiry - now)}  •  ${dateFormat.format(Date(a.expiry))}"
            else -> "Đang chờ hồi  •  còn ${duration(a.expiry + DAY - now)}  •  ${dateFormat.format(Date(a.expiry))}"
        }
    }

    private fun duration(ms: Long): String {
        val total = (ms.coerceAtLeast(0) / 1000)
        val d = total / 86400
        val h = (total % 86400) / 3600
        val m = (total % 3600) / 60
        return if (d > 0) "${d} ngày ${h} giờ" else "${h} giờ ${m} phút"
    }

    private fun smallButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        textSize = 14f
        minWidth = dp(34)
        minimumWidth = dp(34)
        minHeight = dp(38)
        minimumHeight = dp(38)
        setPadding(0, 0, 0, 0)
        setOnClickListener { action() }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun addAccount() {
        val input = EditText(this).apply { hint = "Tên tài khoản" }
        AlertDialog.Builder(this)
            .setTitle("Thêm tài khoản")
            .setView(input)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Thêm") { _, _ ->
                val n = input.text.toString().trim()
                if (n.isNotEmpty()) {
                    accounts.add(AccountItem(System.nanoTime(), n, "⭐", System.currentTimeMillis() + DAY))
                    saveAccounts(); renderRows()
                }
            }.show()
    }

    private fun rename(item: AccountItem) {
        val input = EditText(this).apply {
            setText(item.name)
            setSelection(text.length)
        }
        AlertDialog.Builder(this).setTitle("Đổi tên")
            .setView(input).setNegativeButton("Hủy", null)
            .setPositiveButton("Lưu") { _, _ ->
                val n = input.text.toString().trim()
                if (n.isNotEmpty()) { item.name = n; saveAccounts(); renderRows() }
            }.show()
    }

    private fun editExpiry(item: AccountItem) {
        val cal = Calendar.getInstance().apply { timeInMillis = item.expiry }
        DatePickerDialog(this, { _, year, month, day ->
            val chosen = Calendar.getInstance().apply {
                timeInMillis = item.expiry
                set(Calendar.YEAR, year); set(Calendar.MONTH, month); set(Calendar.DAY_OF_MONTH, day)
            }
            TimePickerDialog(this, { _, hour, minute ->
                chosen.set(Calendar.HOUR_OF_DAY, hour)
                chosen.set(Calendar.MINUTE, minute)
                chosen.set(Calendar.SECOND, 0)
                item.expiry = chosen.timeInMillis
                saveAccounts(); renderRows()
            }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun chooseAvatar(item: AccountItem) {
        val icons = arrayOf("⭐", "🌟", "✨", "🌙", "☀️", "🌸", "💠", "🩵", "💜", "🪽", "🍀", "🐱")
        AlertDialog.Builder(this).setTitle("Chọn biểu tượng")
            .setItems(icons) { _, which ->
                item.avatar = icons[which]; saveAccounts(); renderRows()
            }.show()
    }

    private fun delete(item: AccountItem) {
        AlertDialog.Builder(this).setTitle("Xóa tài khoản?")
            .setMessage("Xóa ${item.name} khỏi danh sách?")
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Xóa") { _, _ ->
                accounts.remove(item); saveAccounts(); renderRows()
            }.show()
    }

    private fun saveAccounts() {
        val arr = JSONArray()
        accounts.forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.name)
                .put("avatar", it.avatar).put("expiry", it.expiry))
        }
        prefs.edit().putString("accounts", arr.toString()).apply()
    }

    private fun loadAccounts() {
        accounts.clear()
        val raw = prefs.getString("accounts", null) ?: return
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                accounts.add(AccountItem(
                    o.optLong("id", System.nanoTime()),
                    o.optString("name", "Tài khoản"),
                    o.optString("avatar", "⭐"),
                    o.optLong("expiry", System.currentTimeMillis() + DAY)
                ))
            }
        } catch (_: Exception) { accounts.clear() }
    }

    companion object { private const val DAY = 24L * 60L * 60L * 1000L }
}
