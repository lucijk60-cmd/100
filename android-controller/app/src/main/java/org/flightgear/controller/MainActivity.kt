package org.flightgear.controller

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Space
import android.widget.TextView
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.math.sqrt

class MainActivity : Activity() {
    private val bg = Color.rgb(16, 24, 32)
    private val panel = Color.rgb(25, 37, 47)
    private val raised = Color.rgb(33, 48, 59)
    private val mint = Color.rgb(85, 214, 190)
    private val white = Color.rgb(239, 246, 248)
    private val muted = Color.rgb(151, 170, 180)

    private val connector = Executors.newCachedThreadPool()
    private val sender: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor()
    private val outputLock = Any()
    @Volatile private var socket: Socket? = null
    @Volatile private var output: OutputStream? = null
    private lateinit var hostInput: EditText
    private lateinit var portInput: EditText
    private lateinit var connectButton: Button
    private lateinit var statusText: TextView
    private lateinit var rollText: TextView
    private lateinit var pitchText: TextView
    private lateinit var rudderText: TextView
    private lateinit var throttleText: TextView
    @Volatile private var aileron = 0f
    @Volatile private var elevator = 0f
    @Volatile private var rudder = 0f
    @Volatile private var throttle = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        buildInterface()
        sender.scheduleAtFixedRate({ sendControls() }, 250, 100, TimeUnit.MILLISECONDS)
    }

    private fun buildInterface() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(24))
            setBackgroundColor(bg)
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(content)
        }
        setContentView(scroll)

        content.addView(label("FLIGHTGEAR", 12f, mint, true).apply { letterSpacing = 0.16f })
        content.addView(label("REMOTE FLIGHT DECK", 25f, white, true), marginParams(bottom = 4))
        content.addView(label("Companion controller · local network", 13f, muted), marginParams(bottom = 18))

        val connectionCard = card()
        connectionCard.addView(label("CONNECTION", 12f, mint, true), marginParams(bottom = 10))
        val addressRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        hostInput = input("FlightGear IP address", "192.168.1.100", false).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(8) }
        }
        portInput = input("Port", "5401", true).apply {
            layoutParams = LinearLayout.LayoutParams(dp(92), dp(48))
        }
        addressRow.addView(hostInput)
        addressRow.addView(portInput)
        connectionCard.addView(addressRow, marginParams(bottom = 10))
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        connectButton = Button(this).apply {
            text = "CONNECT"
            setTextColor(bg)
            background = rounded(mint, 14)
            isAllCaps = false
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setOnClickListener { if (socket == null) connect() else disconnect("Disconnected") }
        }
        actionRow.addView(connectButton, LinearLayout.LayoutParams(dp(136), dp(46)))
        statusText = label("●  NOT CONNECTED", 12f, muted, true).apply {
            setPadding(dp(12), 0, 0, 0)
        }
        actionRow.addView(statusText)
        connectionCard.addView(actionRow)
        content.addView(connectionCard, marginParams(bottom = 14))

        val controlsCard = card()
        controlsCard.addView(label("FLIGHT CONTROLS", 12f, mint, true), marginParams(bottom = 2))
        controlsCard.addView(label("Touch and drag to command roll and pitch", 12f, muted), marginParams(bottom = 6))
        val joystick = JoystickView().apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(210))
            onAxisChanged = { x, y ->
                aileron = x
                elevator = -y
                rollText.text = "ROLL  ${signed(aileron)}"
                pitchText.text = "PITCH  ${signed(elevator)}"
            }
        }
        controlsCard.addView(joystick)
        val axisLabels = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        rollText = label("ROLL  +0.00", 12f, white, true).apply { gravity = Gravity.CENTER }
        pitchText = label("PITCH  +0.00", 12f, white, true).apply { gravity = Gravity.CENTER }
        axisLabels.addView(rollText, LinearLayout.LayoutParams(0, dp(28), 1f))
        axisLabels.addView(pitchText, LinearLayout.LayoutParams(0, dp(28), 1f))
        controlsCard.addView(axisLabels, marginParams(bottom = 12))

        controlsCard.addView(label("RUDDER", 12f, white, true), marginParams(bottom = 2))
        controlsCard.addView(label("Yaw / ground steering", 11f, muted), marginParams(bottom = 2))
        val rudderSeek = seek(200, 100)
        rudderText = label("CENTER  +0.00", 11f, muted, true).apply { gravity = Gravity.END }
        controlsCard.addView(rudderSeek)
        controlsCard.addView(rudderText, marginParams(bottom = 10))
        rudderSeek.setOnSeekBarChangeListener(seekListener { progress ->
            rudder = (progress - 100) / 100f
            rudderText.text = "RUDDER  ${signed(rudder)}"
        })

        controlsCard.addView(label("THROTTLE", 12f, white, true), marginParams(bottom = 2))
        controlsCard.addView(label("0% idle · 100% full", 11f, muted), marginParams(bottom = 2))
        val throttleSeek = seek(100, 0)
        throttleText = label("THROTTLE  0%", 11f, muted, true).apply { gravity = Gravity.END }
        controlsCard.addView(throttleSeek)
        controlsCard.addView(throttleText)
        throttleSeek.setOnSeekBarChangeListener(seekListener { progress ->
            throttle = progress / 100f
            throttleText.text = "THROTTLE  $progress%"
        })
        content.addView(controlsCard, marginParams(bottom = 14))

        val note = card()
        note.addView(label("SET UP FLIGHTGEAR", 12f, mint, true), marginParams(bottom = 6))
        note.addView(label("Start FlightGear with the property server enabled, for example:\n\n--telnet=socket,bi,60,,5401,tcp\n\nUse the computer's LAN IP above. Keep both devices on the same trusted network. The Telnet property server has no authentication or encryption—never expose its port to the public internet.", 12f, white))
        content.addView(note)
    }

    private fun connect() {
        val host = hostInput.text.toString().trim()
        val port = portInput.text.toString().trim().toIntOrNull()
        if (host.isBlank() || port == null || port !in 1..65535) {
            setStatus("Enter a valid host and port", false)
            return
        }
        connectButton.isEnabled = false
        setStatus("Connecting…", false)
        connector.execute {
            try {
                val newSocket = Socket()
                newSocket.tcpNoDelay = true
                newSocket.keepAlive = true
                newSocket.connect(InetSocketAddress(host, port), 5000)
                newSocket.soTimeout = 1000
                val stream = newSocket.getOutputStream()
                synchronized(outputLock) {
                    socket?.close()
                    socket = newSocket
                    output = stream
                    stream.write("data\r\n".toByteArray(Charsets.UTF_8))
                    stream.flush()
                }
                runOnUiThread {
                    connectButton.isEnabled = true
                    connectButton.text = "DISCONNECT"
                    connectButton.setTextColor(white)
                    connectButton.background = rounded(Color.rgb(194, 79, 77), 14)
                    setStatus("●  CONNECTED · $host:$port", true)
                }
                drainReplies(newSocket)
            } catch (e: Exception) {
                closeSocket()
                runOnUiThread {
                    connectButton.isEnabled = true
                    connectButton.text = "CONNECT"
                    connectButton.setTextColor(bg)
                    connectButton.background = rounded(mint, 14)
                    setStatus("Connection failed: ${e.message ?: "check host/port"}", false)
                }
            }
        }
    }

    private fun drainReplies(activeSocket: Socket) {
        try {
            val reader = BufferedReader(InputStreamReader(activeSocket.getInputStream(), Charsets.UTF_8))
            while (socket === activeSocket && !activeSocket.isClosed) {
                try {
                    reader.readLine() ?: break
                } catch (_: SocketTimeoutException) {
                    // The property server need not reply to every set command.
                }
            }
        } catch (_: Exception) {
            // A remote close is reflected in the connection status below.
        } finally {
            if (socket === activeSocket) {
                closeSocket()
                runOnUiThread {
                    connectButton.isEnabled = true
                    connectButton.text = "CONNECT"
                    connectButton.setTextColor(bg)
                    connectButton.background = rounded(mint, 14)
                    setStatus("Connection closed", false)
                }
            }
        }
    }

    private fun disconnect(message: String) {
        connector.execute {
            closeSocket()
            runOnUiThread {
                connectButton.isEnabled = true
                connectButton.text = "CONNECT"
                connectButton.setTextColor(bg)
                connectButton.background = rounded(mint, 14)
                setStatus(message, false)
            }
        }
    }

    private fun closeSocket() {
        synchronized(outputLock) {
            try { socket?.close() } catch (_: Exception) { }
            socket = null
            output = null
        }
    }

    private fun sendControls() {
        if (socket == null) return
        val commands = """
            set /controls/flight/aileron ${format(aileron)}
            set /controls/flight/elevator ${format(elevator)}
            set /controls/flight/rudder ${format(rudder)}
            set /controls/engines/engine[0]/throttle ${format(throttle)}
        """.trimIndent().replace("\n", "\r\n") + "\r\n"
        try {
            synchronized(outputLock) {
                output?.write(commands.toByteArray(Charsets.UTF_8))
                output?.flush()
            }
        } catch (e: Exception) {
            runOnUiThread { setStatus("Send error: ${e.message ?: "connection lost"}", false) }
            closeSocket()
        }
    }

    private fun setStatus(message: String, connected: Boolean) {
        statusText.text = if (connected || message.startsWith("●")) message else "●  $message"
        statusText.setTextColor(if (connected) mint else muted)
    }

    private fun format(value: Float) = String.format(Locale.US, "%.3f", value.coerceIn(-1f, 1f))
    private fun signed(value: Float) = String.format(Locale.US, "%+.2f", value)

    private fun seek(maximum: Int, initial: Int) = SeekBar(this).apply {
        max = maximum
        progress = initial
        progressTintList = ColorStateList.valueOf(mint)
        thumbTintList = ColorStateList.valueOf(mint)
        splitTrack = false
    }

    private fun seekListener(update: (Int) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) = update(progress)
        override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
        override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
    }

    private fun input(hintText: String, value: String, numeric: Boolean) = EditText(this).apply {
        hint = hintText
        setText(value)
        setTextColor(white)
        setHintTextColor(muted)
        textSize = 14f
        setSingleLine(true)
        setPadding(dp(12), 0, dp(10), 0)
        background = rounded(raised, 12)
        if (numeric) {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            gravity = Gravity.CENTER
        } else {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background = rounded(panel, 18)
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun rounded(color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun marginParams(bottom: Int = 0) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = dp(bottom) }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        sender.shutdownNow()
        connector.shutdownNow()
        closeSocket()
        super.onDestroy()
    }

    inner class JoystickView : View(this@MainActivity) {
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(89, 112, 125)
            style = Paint.Style.STROKE
            strokeWidth = dp(2).toFloat()
        }
        private val guide = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(59, 77, 89)
            style = Paint.Style.STROKE
            strokeWidth = dp(1).toFloat()
        }
        private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mint
            style = Paint.Style.FILL
        }
        private val knobOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = dp(2).toFloat()
        }
        private val center = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(111, 138, 150)
            style = Paint.Style.FILL
        }
        private var axisX = 0f
        private var axisY = 0f
        var onAxisChanged: ((Float, Float) -> Unit)? = null

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = min(width * 0.39f, height * 0.43f)
            canvas.drawCircle(cx, cy, radius, ring)
            canvas.drawCircle(cx, cy, radius * 0.52f, guide)
            canvas.drawLine(cx - radius, cy, cx + radius, cy, guide)
            canvas.drawLine(cx, cy - radius, cx, cy + radius, guide)
            canvas.drawCircle(cx, cy, dp(3).toFloat(), center)
            val knobRadius = dp(24).toFloat()
            val knobX = cx + axisX * (radius - knobRadius)
            val knobY = cy + axisY * (radius - knobRadius)
            canvas.drawCircle(knobX, knobY, knobRadius, knob)
            canvas.drawCircle(knobX, knobY, knobRadius, knobOutline)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val cx = width / 2f
            val cy = height / 2f
            val limit = min(width * 0.39f, height * 0.43f) - dp(24)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    var dx = event.x - cx
                    var dy = event.y - cy
                    val length = sqrt(dx * dx + dy * dy)
                    if (length > limit) {
                        dx = dx / length * limit
                        dy = dy / length * limit
                    }
                    axisX = (dx / limit).coerceIn(-1f, 1f)
                    axisY = (dy / limit).coerceIn(-1f, 1f)
                    onAxisChanged?.invoke(axisX, axisY)
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    axisX = 0f
                    axisY = 0f
                    onAxisChanged?.invoke(0f, 0f)
                    invalidate()
                    performClick()
                    return true
                }
            }
            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }
    }
}
