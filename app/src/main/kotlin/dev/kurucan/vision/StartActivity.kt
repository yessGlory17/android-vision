package dev.kurucan.vision

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import rikka.shizuku.Shizuku

/** Regular app screen: setup status, selection method and entry into VR. */
class StartActivity : ComponentActivity() {
    private lateinit var prefs: Prefs
    private lateinit var list: LinearLayout

    private var pendingStereo = true
    private val roomPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            prefs.room = false
            Toast.makeText(this, "O mapeamento precisa da permissão da câmera", Toast.LENGTH_SHORT).show()
        }
        launch(pendingStereo)
    }

    private val binderReady = Shizuku.OnBinderReceivedListener { runOnUiThread(::render) }
    private val binderDead = Shizuku.OnBinderDeadListener { runOnUiThread(::render) }
    private val permission = Shizuku.OnRequestPermissionResultListener { _, _ -> runOnUiThread(::render) }
    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        prefs.hands = granted
        if (!granted) Toast.makeText(this, "O rastreamento das mãos precisa da câmera", Toast.LENGTH_SHORT).show()
        render()
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        prefs = Prefs(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        setContentView(ScrollView(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF09111D.toInt(), 0xFF111E30.toInt(), 0xFF122C39.toInt()))
            isFillViewport = true
            addView(list, MATCH_PARENT, WRAP_CONTENT)
            setOnApplyWindowInsetsListener { _, insets ->
                val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars())
                list.setPadding(dp(20), bars.top + dp(28), dp(20), bars.bottom + dp(20))
                insets
            }
        })
        Shizuku.addBinderReceivedListenerSticky(binderReady)
        Shizuku.addBinderDeadListener(binderDead)
        Shizuku.addRequestPermissionResultListener(permission)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onDestroy() {
        Shizuku.removeBinderReceivedListener(binderReady)
        Shizuku.removeBinderDeadListener(binderDead)
        Shizuku.removeRequestPermissionResultListener(permission)
        super.onDestroy()
    }

    private fun render() {
        list.removeAllViews()
        list.addView(label("COSMONEX  /  SPATIAL", 12f, 650, 0.68f))
        list.addView(label("Cosmodex", 38f, 700))
        list.addView(label("Seu espaço de trabalho, além da tela.", 16f, 400, 0.75f).apply { setPadding(0, dp(6), 0, dp(24)) })

        card {
            val state = ShellClient.state(this@StartActivity)
            addView(label("Aplicativos Android", 18f, 650))
            val (message, action) = when (state) {
                ShellClient.State.NOT_INSTALLED -> "Instale o Shizuku para abrir aplicativos em janelas virtuais. Não precisa de root." to "Instalar Shizuku"
                ShellClient.State.NOT_RUNNING -> "Inicie o Shizuku pela depuração sem fio. Repita após reiniciar o celular." to "Abrir Shizuku"
                ShellClient.State.NO_PERMISSION -> "Shizuku ativo. Autorize o Cosmodex para abrir aplicativos." to "Autorizar acesso"
                ShellClient.State.READY -> "Pronto para usar. Seus aplicativos serão abertos em janelas virtuais." to null
            }
            addView(label(message, 15f, 400, 0.8f).apply { setPadding(0, dp(6), 0, 0) })
            if (action != null) addView(button(action, false) { resolve(state) }, params(top = 14))
        }

        card {
            addView(label("Controle e interação", 18f, 650))
            addView(label("Use o botão de volume +, controle Bluetooth, mouse ou botão dos óculos.", 15f, 400, 0.8f).apply { setPadding(0, dp(6), 0, dp(6)) })
            addView(toggle("Dock do desktop espacial", prefs.desktopDock) { prefs.desktopDock = it })
            addView(toggle("Selecionar pelo olhar", prefs.dwell) { prefs.dwell = it })
            addView(toggle("Rastrear mãos (câmera traseira livre)", prefs.hands) {
                if (it && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
                    cameraPermission.launch(Manifest.permission.CAMERA)
                else prefs.hands = it
            })
        }

        card {
            addView(label("Ambiente", 18f, 650))
            addView(label("Mapeie o ambiente ao entrar para posicionar janelas no espaço. As imagens da câmera ficam no celular.", 15f, 400, 0.8f).apply { setPadding(0, dp(6), 0, dp(6)) })
            addView(toggle("Mapear ambiente ao entrar", prefs.room) { prefs.room = it })
        }

        card {
            addView(label("Gravação", 18f, 650))
            addView(label(
                "Grava a sessão em vídeo 1080p sem áudio. " +
                    "O vídeo é salvo em Movies/Vision. A gravação pode aquecer o celular.",
                15f, 400, 0.8f,
            ).apply { setPadding(0, dp(6), 0, dp(6)) })
            addView(toggle("Gravar sessão", prefs.demo) { prefs.demo = it })
        }

        card {
            addView(label("Link Assistant · IA opcional", 18f, 650))
            val configured = AssistantClient.config(this@StartActivity) != null
            addView(label(if (configured) "Conectado a um servidor configurado. Diga: pergunte à IA..." else "Desativado. Os comandos locais continuam disponíveis.", 15f, 400, 0.8f))
            addView(button("Configurar IA", false) { configureAssistant() }, params(top = 12))
            addView(toggle("Ler respostas em voz alta", prefs.speakAnswers) { prefs.speakAnswers = it })
            addView(label("Ativação experimental: no VR, selecione o ícone de ondas ou botão L1. Diga apenas Ei, Link; depois diga o comando. A escuta local dura até 60 segundos e termina ao sair do VR.", 13f, 400, 0.8f).apply { setPadding(0, dp(6), 0, dp(6)) })
            addView(label("Velocidade da voz: ${prefs.speechRate}%", 15f, 500, 0.85f))
            addView(android.widget.SeekBar(this@StartActivity).apply {
                max = 50; progress = prefs.speechRate - 75
                contentDescription = "Velocidade da voz"
                setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: android.widget.SeekBar?, value: Int, fromUser: Boolean) {
                        if (fromUser) prefs.speechRate = 75 + value
                    }
                    override fun onStartTrackingTouch(bar: android.widget.SeekBar?) = Unit
                    override fun onStopTrackingTouch(bar: android.widget.SeekBar?) { render() }
                })
            }, params(top = 4))
            addView(label("Utiliza uma voz em português instalada no Android, sem enviar o texto a um serviço de voz online.", 13f, 400, 0.7f))
        }

        list.addView(button("Modo vestível · fones", true) { startActivity(Intent(this, WearableActivity::class.java)) }, params(top = 10))
        list.addView(button("Entrar em VR", false) { enter(true) }, params(top = 10))
        list.addView(button("Testar sem óculos", false) { enter(false) }, params(top = 10))
        list.addView(label("Para sair, use o ícone de saída ou o gesto de voltar na tela inicial.", 13f, 400, 0.7f).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, 0)
        })
    }

    private fun configureAssistant() {
        val current = AssistantClient.config(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val endpoint = android.widget.EditText(this).apply {
            hint = "https://seu-servidor/ask"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine()
            setText(current?.endpoint ?: "")
        }
        val token = android.widget.EditText(this).apply {
            hint = "Token de acesso do seu servidor"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine()
            setText(current?.token ?: "")
        }
        content.addView(endpoint)
        content.addView(token)
        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle("IA opcional")
            .setMessage("Somente perguntas iniciadas com 'pergunte à IA' serão enviadas ao servidor indicado. No modo vestível, se você ativar contexto, até duas trocas anteriores da mesma sessão também serão enviadas. Não envie dados sensíveis. A chave da OpenAI fica no servidor, nunca aqui.")
            .setView(content)
            .setPositiveButton("Salvar", null)
            .setNegativeButton("Cancelar", null)
            .setNeutralButton("Desativar") { _, _ -> AssistantClient.clear(this); render() }
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (AssistantClient.save(this, endpoint.text.toString(), token.text.toString())) {
                    dialog.dismiss(); render()
                } else endpoint.error = "Informe uma URL HTTPS e um token de acesso válido"
            }
        }
        dialog.show()
    }

    private fun enter(stereo: Boolean) {
        if (prefs.room && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            pendingStereo = stereo
            roomPermission.launch(Manifest.permission.CAMERA)
        } else launch(stereo)
    }

    private fun launch(stereo: Boolean) {
        prefs.stereo = stereo
        startActivity(Intent(this, VrActivity::class.java))
    }

    private fun resolve(state: ShellClient.State) {
        val opened = runCatching {
            when (state) {
                ShellClient.State.NOT_INSTALLED ->
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${ShellClient.SHIZUKU}")))
                ShellClient.State.NOT_RUNNING ->
                    startActivity(packageManager.getLaunchIntentForPackage(ShellClient.SHIZUKU)!!)
                ShellClient.State.NO_PERMISSION ->
                    if (Shizuku.shouldShowRequestPermissionRationale()) startActivity(packageManager.getLaunchIntentForPackage(ShellClient.SHIZUKU)!!)
                    else Shizuku.requestPermission(1)
                ShellClient.State.READY -> Unit
            }
        }
        if (opened.isFailure) Toast.makeText(this, "Não foi possível abrir o Shizuku", Toast.LENGTH_SHORT).show()
    }

    private fun card(build: LinearLayout.() -> Unit) {
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
            background = GradientDrawable().apply {
                cornerRadius = dp(26).toFloat()
                setColor(0x26FFFFFF)
                setStroke(dp(1), 0x33FFFFFF)
            }
            build()
        }
        list.addView(view, params(bottom = 14))
    }

    private fun label(value: String, size: Float, weight: Int, alpha: Float = 1f) = TextView(this).apply {
        text = value
        textSize = size
        typeface = resources.getFont(R.font.inter)
        fontVariationSettings = "'wght' $weight"
        setTextColor(Color.argb((alpha * 255).toInt(), 255, 255, 255))
        setLineSpacing(0f, 1.1f)
    }

    private fun button(value: String, primary: Boolean, action: () -> Unit): View = label(value, 17f, 600).apply {
        gravity = Gravity.CENTER
        minHeight = dp(54)
        if (primary) setTextColor(0xFF1C2433.toInt())
        val shape = GradientDrawable().apply {
            cornerRadius = dp(27).toFloat()
            setColor(if (primary) Color.WHITE else 0x33FFFFFF)
        }
        background = RippleDrawable(ColorStateList.valueOf(0x33000000), shape, null)
        isClickable = true
        isFocusable = true
        setOnClickListener { action() }
    }

    @Suppress("UseSwitchCompatOrMaterialCode")
    private fun toggle(title: String, value: Boolean, change: (Boolean) -> Unit): View = Switch(this).apply {
        text = title
        textSize = 16f
        typeface = resources.getFont(R.font.inter)
        setTextColor(Color.WHITE)
        minHeight = dp(52)
        isChecked = value
        thumbTintList = ColorStateList.valueOf(Color.WHITE)
        trackTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(0xFF57CDEB.toInt(), 0x88FFFFFF.toInt()))
        setOnCheckedChangeListener { _, checked -> change(checked) }
    }

    private fun params(top: Int = 0, bottom: Int = 0) =
        LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(0, dp(top), 0, dp(bottom)) }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
