package vn.accounttimer.app

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.view.DragEvent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.widget.GridLayout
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
    private var draggingId: Long? = null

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
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setOnDragListener { _, event ->
                when (event.action) {
                    DragEvent.ACTION_DRAG_STARTED -> true
                    DragEvent.ACTION_DRAG_LOCATION -> true
                    DragEvent.ACTION_DROP -> {
                        val sourceId = draggingId
                        if (sourceId != null) {
                            val from = accounts.indexOfFirst { it.id == sourceId }
                            if (from >= 0) {
                                var target = childCount
                                for (i in 0 until childCount) {
                                    val child = getChildAt(i)
                                    if (event.y < child.y + child.height / 2f) {
                                        target = i
                                        break
                                    }
                                }
                                val item = accounts.removeAt(from)
                                val adjustedTarget = if (from < target) target - 1 else target
                                accounts.add(adjustedTarget.coerceIn(0, accounts.size), item)
                                saveAccounts()
                            }
                        }
                        true
                    }
                    DragEvent.ACTION_DRAG_ENDED -> {
                        draggingId = null
                        renderRows()
                        true
                    }
                    else -> true
                }
            }
        }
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
            val avatar = AccountAvatarView(this, item.avatar).apply {
                setOnClickListener { chooseAvatar(item) }
                contentDescription = "Chọn biểu tượng cho " + item.name
            }
            row.addView(avatar, LinearLayout.LayoutParams(dp(42), dp(42)))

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
                draggingId = item.id
                val clip = ClipData.newPlainText("account_id", item.id.toString())
                row.startDrag(clip, View.DragShadowBuilder(row), row, 0)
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
                    accounts.add(AccountItem(System.nanoTime(), n, "clock", System.currentTimeMillis() + DAY))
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
        val choices = listOf(
            "clock" to "Đồng hồ", "star" to "Ngôi sao", "moon" to "Mặt trăng", "sun" to "Mặt trời",
            "diamond" to "Kim cương", "heart" to "Trái tim", "leaf" to "Lá", "shield" to "Khiên",
            "crown" to "Vương miện", "bolt" to "Tia sét", "flower" to "Hoa", "planet" to "Hành tinh",
            "cat" to "Mèo", "gem" to "Pha lê", "cloud" to "Mây", "flame" to "Ngọn lửa",
            "butterfly" to "Bướm", "bird" to "Chim", "rabbit" to "Thỏ", "fox" to "Cáo",
            "bear" to "Gấu", "dog" to "Chó", "paw" to "Dấu chân", "fish" to "Cá",
            "whale" to "Cá voi", "turtle" to "Rùa", "dragon" to "Rồng", "unicorn" to "Kỳ lân",
            "mushroom" to "Nấm", "cherry" to "Anh đào", "apple" to "Táo", "orange" to "Cam",
            "grape" to "Nho", "strawberry" to "Dâu tây", "cactus" to "Xương rồng", "tree" to "Cây",
            "mountain" to "Núi", "wave" to "Sóng biển", "sailboat" to "Thuyền buồm", "rocket" to "Tên lửa",
            "comet" to "Sao chổi", "galaxy" to "Thiên hà", "sparkle" to "Lấp lánh", "snowflake" to "Bông tuyết",
            "rain" to "Mưa", "rainbow" to "Cầu vồng", "umbrella" to "Ô", "key" to "Chìa khóa",
            "lock" to "Ổ khóa", "book" to "Sách", "pencil" to "Bút chì", "camera" to "Máy ảnh",
            "music" to "Nốt nhạc", "headphones" to "Tai nghe", "gamepad" to "Tay cầm", "trophy" to "Cúp",
            "medal" to "Huy chương", "gift" to "Hộp quà", "bell" to "Chuông", "coffee" to "Cà phê"
        )
        lateinit var dialog: AlertDialog
        val grid = GridLayout(this).apply {
            columnCount = 4
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        choices.forEach { (id, label) ->
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(7), dp(4), dp(7))
                setOnClickListener {
                    item.avatar = id
                    saveAccounts()
                    dialog.dismiss()
                    renderRows()
                }
            }
            cell.addView(AccountAvatarView(this, id), LinearLayout.LayoutParams(dp(46), dp(46)))
            cell.addView(TextView(this).apply {
                text = label
                textSize = 10f
                gravity = Gravity.CENTER
                setTextColor(Color.rgb(55, 62, 78))
            })
            val lp = GridLayout.LayoutParams().apply {
                width = dp(76)
                height = dp(78)
                setMargins(dp(2), dp(2), dp(2), dp(2))
            }
            grid.addView(cell, lp)
        }
        val pickerScroll = ScrollView(this).apply {
            isFillViewport = true
            addView(grid)
        }
        dialog = AlertDialog.Builder(this)
            .setTitle("Chọn biểu tượng")
            .setView(pickerScroll)
            .setNegativeButton("Đóng", null)
            .create()
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.92f).toInt(),
            (resources.displayMetrics.heightPixels * 0.78f).toInt()
        )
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
                    o.optString("avatar", "star").let { id -> if (id in setOf("clock", "star", "moon", "sun", "diamond", "heart", "leaf", "shield", "crown", "bolt", "flower", "planet", "cat", "gem", "cloud", "flame", "butterfly", "bird", "rabbit", "fox", "bear", "dog", "paw", "fish", "whale", "turtle", "dragon", "unicorn", "mushroom", "cherry", "apple", "orange", "grape", "strawberry", "cactus", "tree", "mountain", "wave", "sailboat", "rocket", "comet", "galaxy", "sparkle", "snowflake", "rain", "rainbow", "umbrella", "key", "lock", "book", "pencil", "camera", "music", "headphones", "gamepad", "trophy", "medal", "gift", "bell", "coffee")) id else "star" },
                    o.optLong("expiry", System.currentTimeMillis() + DAY)
                ))
            }
        } catch (_: Exception) { accounts.clear() }
    }

private class AccountAvatarView(context: android.content.Context, private val avatarId: String) : View(context) {
    private val emoji = mapOf(
        "clock" to "⏰", "star" to "🌟", "moon" to "🌙", "sun" to "🌞",
        "diamond" to "💎", "heart" to "💗", "leaf" to "🍀", "shield" to "🛡️",
        "crown" to "👑", "bolt" to "⚡", "flower" to "🌸", "planet" to "🪐",
        "cat" to "🐱", "gem" to "🩷", "cloud" to "☁️", "flame" to "🔥",
        "butterfly" to "🦋", "bird" to "🐦", "rabbit" to "🐰", "fox" to "🦊",
        "bear" to "🐻", "dog" to "🐶", "paw" to "🐾", "fish" to "🐠",
        "whale" to "🐳", "turtle" to "🐢", "dragon" to "🐲", "unicorn" to "🦄",
        "mushroom" to "🍄", "cherry" to "🍒", "apple" to "🍎", "orange" to "🍊",
        "grape" to "🍇", "strawberry" to "🍓", "cactus" to "🌵", "tree" to "🌳",
        "mountain" to "🏔️", "wave" to "🌊", "sailboat" to "⛵", "rocket" to "🚀",
        "comet" to "☄️", "galaxy" to "🌌", "sparkle" to "✨", "snowflake" to "❄️",
        "rain" to "🌧️", "rainbow" to "🌈", "umbrella" to "☂️", "key" to "🗝️",
        "lock" to "🔒", "book" to "📚", "pencil" to "✏️", "camera" to "📸",
        "music" to "🎵", "headphones" to "🎧", "gamepad" to "🎮", "trophy" to "🏆",
        "medal" to "🏅", "gift" to "🎁", "bell" to "🔔", "coffee" to "🧋"
    )
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val side = minOf(width, height).toFloat()
        val symbol = emoji[avatarId] ?: "🌟"
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = side * 0.76f
        paint.typeface = android.graphics.Typeface.DEFAULT
        val metrics = paint.fontMetrics
        val baseline = height / 2f - (metrics.ascent + metrics.descent) / 2f
        canvas.drawText(symbol, width / 2f, baseline, paint)
    }
}

    companion object { private const val DAY = 24L * 60L * 60L * 1000L }
}
