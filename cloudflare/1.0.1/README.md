# Minima Soul 1.0.1 · Preparação

A base android-auto do GitHub indicava 0.1.0 (1). Preserve o projeto local da versão de teste 1.0.0 (2). Trabalhe em uma cópia. Compare Catalog.java antes de aplicar a alteração. Preserve o identificador com.minimasoul.player, a configuração de assinatura e todos os ajustes locais. Confira no Play Console se o código 3 está disponível antes de gerar o AAB.

1. Criar bucket privado minima-soul-media e copiar os 48 arquivos verificados para a raiz. Manter o armazenamento atual para clientes antigos.
2. Criar Worker separado minima-soul-media no subdomínio minimasoul-music.workers.dev. Usar vínculo R2 MEDIA_BUCKET e limitador MEDIA_RATE_LIMITER com namespace próprio, 120 requisições por 60 segundos. Não copiar o painel ou a chave DEV.
3. Publicar worker.mjs somente no novo Worker. Conferir o endereço exato. Executar verificar.ps1 no Windows com a pasta local dos arquivos. Validar que os 48 tamanhos coincidem e os 12 áudios aceitam HTTP 206.
4. Aplicar a alteração ao projeto local copiado. Testar reprodução, troca de faixa, avanço, contadores e Android Auto antes de assinar e enviar para a faixa de teste fechado já existente. Não publicar o pacote .dev.
5. O espelho contém uma lista fixa de 48 arquivos. Novos caminhos continuam no fluxo original. Se o Worker falhar, os arquivos espelhados ficam indisponíveis para os clientes atualizados até a recuperação. A remoção de uma música do catálogo não revoga seu link, remova também seu nome do Worker se precisar interromper o acesso.
