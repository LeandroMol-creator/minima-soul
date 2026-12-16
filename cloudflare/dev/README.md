# Compartilhamento no Minima Soul DEV

O arquivo worker.mjs contém o código completo do Worker minima-soul-dev-media. A publicação é manual. Preserve uma cópia do código atual antes de substituir o conteúdo de worker.js no painel Cloudflare. Mantenha o bucket privado e os vínculos MEDIA_BUCKET e MEDIA_RATE_LIMITER.

1. No Android Studio, abra o terminal do projeto android e execute `.\gradlew.bat :app:signingReport` no PowerShell. Se o terminal usar um Java incompatível, execute a tarefa signingReport pelo painel Gradle do Android Studio. Copie somente o SHA-256 da variante debug.
2. Em Settings do Worker DEV, crie a variável de texto DEV_SHA256 com a impressão digital SHA-256 do certificado de depuração, em hexadecimal com dois-pontos. Não envie chaves privadas ou arquivos de assinatura.
3. Em Edit code, substitua o código do Worker DEV pelo conteúdo completo de worker.mjs e publique. Verifique `/.well-known/assetlinks.json` no domínio do Worker. Deve conter com.minimasoul.player.dev e o SHA-256 correto. Nunca use a assinatura de depuração para o domínio oficial.
4. Atualize o APK DEV no celular. Compartilhe uma faixa, um álbum e um artista. Teste o endereço no navegador e no celular. Se a verificação do Android ainda não ocorreu, use o botão Abrir no Minima Soul DEV na página. A prévia depende do aplicativo de mensagens.
5. Confirme que rain.mp3 ainda toca e permite avançar. Se necessário, restaure o Worker anterior. O aplicativo mantém os links de áudio anteriores quando a página de compartilhamento não responde corretamente.

Os testes em `node test.mjs` simulam o catálogo e o armazenamento. As páginas usam apenas os dados publicados do catálogo DEV e a chave pública do cliente. Reproduções no navegador não são contadas pelo aplicativo.
