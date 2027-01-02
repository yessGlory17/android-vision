# Minerva Assistant — Grok e Fish Audio

Servidor Node.js 22+ sem dependências adicionais. **Não está implantado.** Pode rodar no PC atrás de um proxy HTTPS ou como Vercel Functions. As chaves dos provedores ficam somente no ambiente do servidor, nunca no APK ou no Git.

Configuração do servidor:

- `COSMODEX_ACCESS_TOKEN`: token aleatório de 32 a 256 caracteres para autenticar o Android.
- `XAI_API_KEY`: chave do Grok. Com ela, Grok é o provedor padrão.
- `XAI_MODEL`: modelo do Grok, padrão `grok-4.7`; confirme que sua conta tem acesso.
- `AI_PROVIDER`: opcional, `grok` ou `openai`. Para manter OpenAI, configure `AI_PROVIDER=openai`, `OPENAI_API_KEY` e `OPENAI_MODEL`.
- `FISH_API_KEY`: habilita a rota `/speak` de síntese de voz.
- `FISH_MODEL`: padrão `s3-pro`.
- `FISH_VOICE_ID`: padrão oficial da Minerva `ea3bf7f7c7af4b59be4715013e1c4428`; pode ser sobrescrito pela configuração do servidor.
- `PORT`: padrão 8080.

No PC, preencha `backend/.env` com as duas chaves de API. O arquivo local já contém um `COSMODEX_ACCESS_TOKEN` aleatório e está ignorado pelo Git; `backend/.env.example` é apenas um modelo sem segredos. Inicie com `node --env-file=backend/.env backend/server.mjs` na raiz do projeto. O servidor escuta em `127.0.0.1:8080` por padrão.

## Hospedagem na Vercel

Importe o repositório como projeto Vercel sem framework, com **`backend`** como Root Directory. `backend/vercel.json` mapeia `/ask` e `/speak` para as funções Node em `backend/api/`. Configure no projeto, para Production, `COSMODEX_ACCESS_TOKEN`, `XAI_API_KEY` e `FISH_API_KEY`; configure `FISH_VOICE_ID` se desejar uma voz específica. O token deve ser exatamente o mesmo salvo no app, mas não coloque as chaves Grok/Fish no Android. A URL no app será `https://<seu-projeto>.vercel.app/ask`.

Cada instância de função tem seus próprios contadores em memória; os limites de 50 chamadas por dia do servidor local **não são um limite global na Vercel**. Antes de uso contínuo, configure limites de gasto no Grok e na Fish Audio e um limitador persistente ou regra de rate limit no endpoint. O áudio é limitado a 4 MiB no backend para ficar abaixo do limite de resposta de 4,5 MB da Vercel; uma fala maior retorna erro e o app tenta a voz offline. As funções aguardam até 45 segundos pelo provedor; confirme o tempo máximo de execução do plano Vercel antes do uso real.

Para o celular alcançar o PC, publique o servidor por um endereço **HTTPS confiável e privado**. Uma opção é instalar Tailscale no PC e no celular, entrar na mesma rede Tailscale e executar `tailscale serve 8080` no PC. Use no aplicativo a URL HTTPS mostrada pelo Tailscale, terminada em `/ask`, e o valor de `COSMODEX_ACCESS_TOKEN` do `.env`. O PC e o servidor precisam estar ligados e conectados durante as conversas. Não exponha a porta HTTP 8080 diretamente à internet.

Na tela inicial, ative **Ler respostas em voz alta** e **Usar voz Fish Audio (servidor)**. A rota `/speak` é derivada da URL `/ask`. Diga “pergunte à IA: o que é Kotlin?”; a resposta aparece em texto e, se a opção estiver ativa, é sintetizada pela Fish Audio. Se a síntese falhar, o aplicativo tenta a voz portuguesa offline do Android.

As chaves `XAI_API_KEY` e `FISH_API_KEY` são configuradas uma vez no servidor, fora do APK. O Android salva somente a URL HTTPS e o `COSMODEX_ACCESS_TOKEN` nas preferências privadas do aplicativo. Atualizações instaladas por cima do mesmo `applicationId`, com a mesma assinatura e `versionCode` crescente, preservam essas preferências. O workflow só publica o APK se o segredo `MINERVA_DEBUG_KEYSTORE_BASE64` estiver configurado no GitHub. Ele deve conter um keystore de depuração persistente com alias `androiddebugkey` e senha `android`. Gere-o **uma única vez**, guarde uma cópia privada fora do repositório e configure o segredo no GitHub. A primeira troca de assinatura pode exigir uma única reinstalação se o APK já instalado tiver sido assinado por outra chave. Depois, não troque a chave entre atualizações. Para distribuição pública futura, migre para uma chave de release com um plano de transição. Nunca coloque as chaves das APIs ou o keystore no APK ou no repositório.

Somente a pergunta iniciada explicitamente com “pergunte à IA” é enviada ao servidor. O reconhecimento de fala existente entrega texto, não áudio, ao servidor. O texto da resposta é enviado à Fish Audio apenas quando a opção de voz online está ativa. O servidor solicita `store:false` à API de respostas do Grok; isso não equivale a garantia de retenção zero. O modelo não recebe acesso aos comandos ou dados do celular.

O servidor limita a 50 perguntas e 50 sínteses por dia e por processo. Esses limites são reiniciados com o processo; configure limites de gasto nos provedores e rate limit persistente antes de produção. Não registre corpos ou cabeçalhos de requisições no proxy. Revogue o token se o dispositivo for perdido. A velocidade ajustável na tela inicial afeta a voz offline; o MP3 da Fish Audio usa a velocidade definida pelo modelo.

Teste local sem chaves e sem chamadas aos provedores: `node --test backend/server.test.mjs`. O teste usa respostas simuladas. A compilação Android e a conversa real exigem validação separada.

Código derivado do Android Vision sob GPL-3.0.
