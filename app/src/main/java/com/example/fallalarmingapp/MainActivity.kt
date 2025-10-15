package com.example.fallalarmingapp
import android.content.Intent
import android.app.Dialog
import android.webkit.WebViewClient
import android.os.Bundle
import android.webkit.WebView
import android.widget.Button
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.textfield.TextInputEditText
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {
    lateinit var scr: WebView
    private var link: String = "http://192.168.0.57:5000" // default link
    private lateinit var status: TextView
    private val client: OkHttpClient = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private var sseThread: Thread? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        val connectbtn = findViewById<Button>(R.id.connectbtn)
        status = findViewById(R.id.status)
        scr = findViewById<WebView>(R.id.vdoviewer)
        val linktxt = findViewById<TextView>(R.id.link)
        try {
            setweb()
        }
        catch (e: Exception) {
            linktxt.text = "Connection lost, retrying..."
        }
        linktxt.text = link
        startSSE() // auto-connect on app start

        connectbtn.setOnClickListener {
            show_dialog()
            linktxt.text = link
            restartSSE() // reconnect to new link
            setweb()
        }
    }

    fun show_dialog() {
        val dialog = Dialog(this)
        dialog.setContentView(R.layout.newlinkdialog)

        val cancelbtn = dialog.findViewById<Button>(R.id.cancelbtn)
        val nextbtn = dialog.findViewById<Button>(R.id.nextbtn)
        val newlink_input = dialog.findViewById<TextInputEditText>(R.id.newlink)

        newlink_input.setText(link) // prefill current link

        nextbtn.setOnClickListener {
            val newlink = newlink_input.text.toString()
            link = newlink
            dialog.dismiss()
        }

        cancelbtn.setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun restartSSE() {
        // Stop existing thread if running
        sseThread?.interrupt()
        startSSE()
    }

    private fun startSSE() {
        val uselink = "$link/stream"
        sseThread = thread {
            while (!Thread.currentThread().isInterrupted) {
                try {
                    val request = Request.Builder()
                        .url(uselink)
                        .build()

                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            runOnUiThread { status.text = "Failed: ${response.code}" }
                            Thread.sleep(2000)
                            return@use
                        }

                        val reader = BufferedReader(InputStreamReader(response.body!!.byteStream()))
                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            if (line!!.startsWith("data:")) {
                                val message = line!!.substring(5).trim()
                                runOnUiThread {
                                    status.text = message
                                    if (message == "FALL_DETECTED"){
                                        runOnUiThread {
                                            val intent = Intent(this@MainActivity, AlarmActivity::class.java)
                                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            startActivity(intent)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    if (!Thread.currentThread().isInterrupted) {
                        runOnUiThread { status.text = "Connection lost, retrying..." }
                        Thread.sleep(2000)
                    } else break
                }
            }
        }
    }
    fun setweb(){
        val connectlink = "$link/video_feed"
        scr.settings.javaScriptEnabled = true
        scr.webViewClient = WebViewClient() // keeps navigation inside app
        scr.loadUrl(connectlink)
    }
}
