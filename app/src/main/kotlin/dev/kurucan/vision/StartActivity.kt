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

    private val mascotPicker=registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if(uri!=null) {
            val ok=MinervaMascot.import(this,uri)
            if(ok) prefs.mascotVisible=true
            Toast.makeText(this,if(ok) "Minerva importada" else "Selecione a prancha PNG RC42 (1024 × 832)",Toast.LENGTH_SHORT).show()
            render()
        }
    }
    private val animationPicker=registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if(uri!=null) {
            val ok=MascotAnimationAtlas.import(this,uri)
            if(ok) prefs.mascotVisible=true
            Toast.makeText(this,if(ok) "5 animações importadas" else "Selecione Minerva_RC43_Animacoes.png (2560 × 2880)",Toast.LENGTH_SHORT).show()
            render()
        }
    }
    private val extraAnimationPicker=registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if(uri!=null) {
            val ok=MascotAnimationAtlas.import(this,uri,extra=true)
            if(ok) prefs.mascotVisible=true
            Toast.makeText(this,if(ok) "5 animações extras importadas" else "Selecione Minerva_RC44_Animacoes_Extras.png (2560 × 2880)",Toast.LENGTH_SHORT).show()
            render()
        }
    }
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
        list.addView(label("COSMONEX  /  SPATIAL OS", 12f, 650, 0.68f))
        list.addView(label("MINERVA", 38f, 700))
        list.addView(label("SPATIAL OS  ·  "+BuildConfig.VERSION_NAME, 12f, 650, 0.75f))
        list.addView(label("Seu desktop Android em realidade virtual · " + BuildConfig.VERSION_NAME, 16f, 400, 0.75f).apply { setPadding(0, dp(6), 0, dp(24)) })

        card {
            val state = ShellClient.state(this@StartActivity)
            addView(label("Aplicativos Android", 18f, 650))
            val (message, action) = when (state) {
                ShellClient.State.NOT_INSTALLED -> "Instale o Shizuku para abrir aplicativos em janelas virtuais. Não precisa de root." to "Instalar Shizuku"
                ShellClient.State.NOT_RUNNING -> "Inicie o Shizuku pela depuração sem fio. Repita após reiniciar o celular." to "Abrir Shizuku"
                ShellClient.State.NO_PERMISSION -> "Shizuku ativo. Autorize o Minerva para abrir aplicativos." to "Autorizar acesso"
                ShellClient.State.READY -> "Shizuku autorizado. A compatibilidade de cada aplicativo será verificada ao abrir uma janela." to null
            }
            addView(label(message, 15f, 400, 0.8f).apply { setPadding(0, dp(6), 0, 0) })
            if (action != null) addView(button(action, false) { resolve(state) }, params(top = 14))
        }

        card {
            addView(label("Controle e interação", 18f, 650))
            addView(label("Conecte o mouse Bluetooth nas configurações do Android antes de colocar os óculos. Na Minerva, mova o mouse para assumir o cursor; clique esquerdo seleciona e arrasta, direito abre opções espaciais (ou contexto do DeX), roda rola e clique do meio abre opções Minerva. Volume + e controle Bluetooth continuam disponíveis.", 15f, 400, 0.8f).apply { setPadding(0, dp(6), 0, dp(6)) })
            addView(label("Se perder a mão no VR, olhe para o painel de emergência abaixo da visão por 1,8 segundo. Selecione Olhar para navegar ou Mãos para tentar recuperar a câmera. Em Ajustes, use Simular perda da mão (15 s).", 14f, 400, 0.82f))
            addView(toggle("Mouse relativo (opcional)", prefs.relativeMouse) { prefs.relativeMouse = it })
            addView(label("ChatGPT: menu rápido > ChatGPT abre a estação Pesquisa / Produção / Revisão. Retomar preserva a aba atual. Use apps ou navegadores diferentes para outras telas. Interface: controles inferiores aparecem apenas na tela ativa. Clique na janela ou na barra superior para ativá-la. Menu rápido: clique direito ou do meio. Setas selecionam, Enter confirma e Esc fecha. Janelas reúne tarefas e organização; Sistema reúne ajustes. Teclado: Ctrl+Alt+1/2/3 alterna monitores; M abre gerenciador; K busca comandos; B área de transferência; C central; D foco; L traz monitor; P abre presets; T recentes; R tarefa anterior; PgUp/PgDn ajusta distância; A une/separa arco; G reúne; H abre Apps; F alterna cinema. Mantenha Ctrl+Alt para os atalhos.", 13f, 400, 0.8f))
            addView(toggle("Dock do desktop espacial", prefs.desktopDock) { prefs.desktopDock = it })
            addView(toggle("Mostrar FPS no painel", prefs.showDiagnostics) { prefs.showDiagnostics = it })
            addView(toggle("Perfil GPU S24 FE", prefs.s24Profile) { prefs.s24Profile = it })
            addView(toggle("Economia por monitor", prefs.adaptiveMonitors) { prefs.adaptiveMonitors = it })
            addView(toggle("Encaixe magnético de janelas", prefs.magneticWindows) { prefs.magneticWindows = it })
            addView(label("Prioriza monitor ativo e sob o cursor. Telas secundárias recebem menos atualizações. Não fecha nem pausa aplicativos.", 13f, 400, 0.8f))
            addView(button("Aplicar configuração S24 FE", false) { prefs.applyS24Profile(); render() }, params(top = 8))
            addView(label("60 Hz de referência, resolução adaptativa, mãos pausadas enquanto o mouse está conectado, mapeamento e gravação desativados ao aplicar. Calibração e layouts preservados.", 13f, 400, 0.8f))
            addView(toggle("Selecionar pelo olhar", prefs.dwell) { prefs.dwell = it })
            addView(toggle("Rastrear mãos (câmera traseira livre)", prefs.hands) {
                if (it && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
                    cameraPermission.launch(Manifest.permission.CAMERA)
                else prefs.hands = it
            })
        }

        card {
            addView(label("Mascote Minerva",18f,650))
            val bundled=runCatching { assets.open("minerva_v9/manifest.json").use{true} }.getOrDefault(false)
            addView(label(if(bundled) "V9.1 integrada · 280 quadros · sem importação" else "Biblioteca antiga · importe as pranchas PNG.",14f,400,.8f))
            if(!bundled){
                addView(button("Importar prancha da Minerva",false) { mascotPicker.launch("image/png") },params(top=10))
                addView(button("Importar animações RC43",false) { animationPicker.launch("image/png") },params(top=8))
                addView(button("Importar sprites extras RC44",false) { extraAnimationPicker.launch("image/png") },params(top=8))
            }
            addView(toggle("Mostrar mascote",prefs.mascotVisible) { prefs.mascotVisible=it })
            addView(toggle("Rotina espontânea",prefs.mascotRoutine) { prefs.mascotRoutine=it })
            addView(toggle("Comentários espontâneos da Minerva",prefs.mascotInitiative){prefs.mascotInitiative=it})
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
            addView(toggle("Compartilhar contexto espacial com a IA",prefs.assistantSpatialContext){prefs.assistantSpatialContext=it})
            addView(label("Opcional: envia somente ambiente virtual, número de monitores, modo cinema e presença de áudio de mídia quando você faz uma pergunta. Não envia imagens nem nomes de aplicativos.",13f,400,.7f))
            addView(button("Memória da Minerva",false){configureMemory()},params(top=8))
            addView(toggle("Ler respostas em voz alta", prefs.speakAnswers) { prefs.speakAnswers = it })
            addView(toggle("Conversa contínua (até 5 retornos)",prefs.continuousDialogue){prefs.continuousDialogue=it})
            addView(label("Após cada resposta falada, abre a escuta local por até 12 segundos. Sessão limitada a 2 minutos; toque novamente ou diga encerrar conversa para parar.",13f,400,.7f))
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
            addView(label(if(FishVoice.config(this@StartActivity)!=null)"Fish Audio ativo · respostas enviadas ao serviço de voz. Alternativa offline em caso de falha." else "Voz offline do Android. Fish Audio opcional.",13f,400,.7f))
            addView(toggle("Fish Audio via servidor (prioritário)",prefs.fishSpeech){prefs.fishSpeech=it})
            addView(button("Configurar voz Fish Audio direta",false){configureFishVoice()},params(top=8))
        }

        list.addView(label("DeX Lab (experimental): no menu Apps, use DeX Lab para testar um monitor virtual Android 16+. O sistema Samsung decide se abre o desktop.", 14f, 400, 0.8f), params(top = 8))
        list.addView(button("Abrir Minerva VR", true) { enter(true) }, params(top = 10))
        list.addView(label("Primeiro uso: abra Lentes no menu VR. Geometria ajusta IPD, distância e distorção. Leitura compara filtros, brilho visual e tom quente. Faça pausas e interrompa se sentir desconforto.", 13f, 400, 0.8f), params(top = 8))
        list.addView(button("Desktop sem óculos", false) { enter(false) }, params(top = 10))
        list.addView(label("Para sair, use o ícone de saída ou o gesto de voltar na tela inicial.", 13f, 400, 0.7f).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, 0)
        })
    }

    private fun configureFishVoice(){
        val current=FishVoice.config(this)
        val content=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(20),dp(8),dp(20),0)}
        val key=android.widget.EditText(this).apply{
            hint="Chave pessoal Fish Audio";inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD;setSingleLine()
            setText(current?.key.orEmpty())
        }
        val voice=android.widget.EditText(this).apply{hint="ID da voz (32 caracteres)";setSingleLine();setText(current?.voice ?: FishVoice.DEFAULT_VOICE_ID)}
        val paid=android.widget.CheckBox(this).apply{text="Usar S3 Pro pago";isChecked=current?.model=="s3-pro"}
        content.addView(key);content.addView(voice);content.addView(paid)
        val dialog=android.app.AlertDialog.Builder(this)
            .setTitle("Voz da Minerva · Fish Audio")
            .setMessage("Opcional. O texto das respostas será enviado ao Fish Audio pela internet. Use sua própria chave, não compartilhada. O modelo gratuito tem limites; o pago pode consumir créditos.")
            .setView(content).setPositiveButton("Salvar",null).setNegativeButton("Cancelar",null)
            .setNeutralButton("Desativar"){_,_->FishVoice.clear(this);render()}.create()
        dialog.setOnShowListener{dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener{
            if(FishVoice.save(this,key.text.toString(),voice.text.toString(),if(paid.isChecked)"s3-pro" else "s3-pro-free")){
                prefs.speakAnswers=true;prefs.fishSpeech=false;dialog.dismiss();render()
            }else voice.error="Confira a chave e o ID da voz"
        }}
        dialog.show()
    }

    private fun configureMemory(){
        MinervaMemory(this).use{memory->
            val enabled=memory.enabled()
            android.app.AlertDialog.Builder(this).setTitle("Memória da Minerva")
                .setMessage("Histórico local: ${memory.count()} conversas. Quando ativa, até 3 interações anteriores resumidas por limite de tamanho são enviadas ao servidor junto com a pergunta. Não registra microfone nem telas.")
                .setPositiveButton(if(enabled)"Desativar" else "Ativar"){_,_->MinervaMemory(this).use{it.setEnabled(!enabled)};render()}
                .setNeutralButton("Apagar histórico"){_,_->android.app.AlertDialog.Builder(this).setMessage("Apagar todas as conversas salvas neste celular?").setPositiveButton("Apagar"){_,_->MinervaMemory(this).use{it.clearHistory()};render()}.setNegativeButton("Cancelar",null).show()}
                .setNegativeButton("Fechar",null).show()
        }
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
            .setMessage("Perguntas explícitas são enviadas ao servidor indicado. Com Fish via servidor, o texto da resposta também é enviado para síntese. Chaves dos provedores ficam no servidor.")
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
