# Minima Soul · Painel DEV

O Worker completo fica em worker.mjs. Sua rota /admin usa o Supabase DEV. Os envios exigem um token válido e uma linha de administrador visível por RLS. O navegador guarda a sessão em memória até sair ou recarregar. O painel não usa a chave de serviço.

## Ativação manual

1. No Supabase do projeto minima-soul-dev (tjfsmxzygsuulqcrbrwf), em Authentication → Users, crie o seu próprio usuário de teste com senha exclusiva e e-mail confirmado. Não compartilhe senha, tokens ou chaves de serviço.
2. Copie o UID da sua própria conta. Em SQL Editor, abra uma consulta no projeto DEV, cole o conteúdo de primeiro-admin.sql e substitua o marcador pelo UID conferido. Execute uma vez. Isso libera o primeiro administrador. A migração de tabelas já foi aplicada.
3. No Cloudflare, abra minima-soul-dev-media e registre a versão ativa em Deployments para poder reverter. Mantenha MEDIA_BUCKET, MEDIA_RATE_LIMITER e DEV_SHA256. Em Edit code, substitua worker.js por todo o conteúdo de worker.mjs e publique. O arquivo inclui a página e o script do painel.
4. Acesse https://minima-soul-dev-media.minimasoul-music.workers.dev/admin e entre com o usuário DEV. Teste a criação de um artista em rascunho. Confira se a faixa Rain, as páginas de compartilhamento e /.well-known/assetlinks.json continuam disponíveis.
5. Para liberar uma música no aplicativo, publique o artista e o álbum antes da faixa. A posição geral começa em 0 e o número da faixa no álbum começa em 1. O aplicativo pode levar cinco minutos para renovar o catálogo.

## Limites

Mídias no R2 continuam acessíveis a quem souber o endereço, inclusive de rascunhos. Nunca envie material confidencial. Substituições preservam os arquivos antigos. Falhas após o envio podem deixar arquivos sem vínculo. Não há exclusão no painel. Confira a sessão antes de cadastros demorados. Os links do artista são armazenados, ainda sem exibição no aplicativo.

## Testes

Use Node 22 ou superior com node test.mjs e node ui-test.mjs. Os testes simulam serviços e o navegador. Para gerar o arquivo completo a partir das fontes, execute node build.mjs.