# Cosmodex Link Assistant — 1.0 RC4

Servidor Node.js 22+ para uso experimental individual, sem dependências adicionais. **Não está implantado.** Hospede atrás de um proxy HTTPS confiável; o servidor HTTP interno não deve ficar exposto diretamente. Configure no ambiente de execução (não no APK, não no GitHub público):

- OPENAI_API_KEY: chave de projeto OpenAI, nunca compartilhar em chat.
- OPENAI_MODEL: identificador de um modelo disponível na conta.
- COSMODEX_ACCESS_TOKEN: token separado e aleatório de pelo menos 32 caracteres (ex.: gerado com openssl rand -hex 32).
- PORT: padrão 8080.

Execute `node backend/server.mjs`. Configure a URL HTTPS completa terminada em /ask e o token de acesso no Cosmodex. Diga "pergunte à IA: o que é Kotlin?". A assinatura ChatGPT não inclui automaticamente créditos da API.

O Android envia somente perguntas explicitamente iniciadas com "pergunte à IA", nunca áudio. Se o contexto temporário for ativado no modo vestível, envia também até duas trocas anteriores da mesma sessão, limitadas a 1000 caracteres por pergunta e 1500 por resposta. O contexto fica em memória no aparelho e é limpo ao encerrar; o servidor não mantém uma sessão persistente. Isso não apaga dados já transmitidos ao provedor. O servidor usa Responses API com store:false; isto não equivale a garantia de retenção zero do provedor. O modelo retorna texto e não pode executar comandos do Android. O token fica nas preferências privadas do aplicativo experimental (não em hardware seguro). O limite em memória é 50 chamadas/dia por processo e uma por vez; reinícios ou múltiplas instâncias podem reiniciar ou multiplicar esse limite. Configure orçamento e limites no provedor e controle de acesso/rate limit persistente antes de produção. Não habilite logs de corpos ou cabeçalhos no proxy. Use HTTPS válido. Revogue o token em caso de perda do dispositivo. Comandos locais não precisam de internet.

Código derivado do Android Vision sob GPL-3.0.
