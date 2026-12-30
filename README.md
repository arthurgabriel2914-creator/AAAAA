# AuroraModeração

> Criado por **oiVoid**

Plugin de moderação completo para **Paper 1.21+** (Java 21) com tema roxo/preto em gradiente claro.

## Recursos
- **Menu** (`/aurora`): jogadores, ações por jogador, punir com duração+motivo, histórico, proteção/voz, aviso por chat.
- **Punições**: `/ban /tempban /ipban /unban /kick /mute /tempmute /unmute /warn /history /banlist` (flag `-s` = silencioso). Funciona com jogadores offline já conhecidos.
- **Vanish** (portado do seu Skript): on/off/toggle/list/status, visibilidade (staff vê brilhando ou ninguém), pickup, avisos falsos de entrada/saída, bossbar, contagem do ping do servidor.
- **Freeze**: `/freeze`, `/unfreeze` — trava movimento, interação, dano e comandos; título na tela; opção de ban ao sair.
- **Invsee completo**: `/invsee` mostra inventário + hotbar + **armadura + mão secundária**, atualiza ao vivo e permite editar (`aurora.invsee.edit`). `/endersee` abre o baú do fim.
- **Voicechat** (Simple Voice Chat): `/vmute /vunmute /vmuteall /vunmuteall /vbroadcast`; mute no chat também cala a voz (configurável).
- **Broadcast**: `/broadcast [title|actionbar|all] <msg>` (aceita MiniMessage).
- **Proteção**: `/lockdown`, `/chat clear|lock|unlock|slow`, antibot (onda de logins), limite de contas/logins por IP, filtro de nick, anti-VPN opcional, filtro de chat (flood, repetição, CAPS, links/IP, palavras), cooldown e bloqueio de comandos (`/pl`, `/version`...).

## Ferramentas da staff
- **Staff chat:** `/sc <msg>` envia; `/sc` sozinho liga/desliga o modo conversa.
- **Modo staff:** `/staff` guarda o inventário, liga vanish e voo e entrega ferramentas (teleporte aleatório, freeze, inventário, painel, vanish, sair). O inventário é devolvido ao sair, ao deslogar ou após uma queda. Nesse modo o inventário fica somente leitura.
- **Notas:** `/note <jogador> [add <texto>|remove <n>]`.
- **Contas ligadas:** `/alts <jogador>`, com alerta quando entra quem divide IP com um banido. IP em comum não prova que é a mesma pessoa.
- **Escala automática:** use `auto` como duração (`/mute nome auto Toxicidade`), configurada em `punishments.escalation`.
- **Limite por cargo:** permissões `aurora.limit.ajudante` / `aurora.limit.moderador` (`punishments.limits`).
- **Discord:** preencha `discord.webhook-url` no `config.yml`.
- Permissões: `aurora.staffchat`, `aurora.staff`, `aurora.note`, `aurora.alts`.

## AuroraProtect (logs + rollback, estilo CoreProtect)

Embutido no AuroraModeração, sem plugin extra. Escrito do zero para o AuroraModeração (inspirado nas funções do CoreProtect, sem usar o código dele).

- **Registra:** blocos (quebrar/colocar/explosão/fogo/baldes, incluindo portas, camas e blocos que caem junto), itens de baús (guardar/retirar + conteúdo de baú quebrado), mortes, chat, comandos e entradas/saídas.
- **Inspetor:** `/vp inspect`, clique esquerdo = bloco, direito = bloco ao lado (ou baú).
- **Busca:** `/vp lookup u:nome t:1h r:10 a:block i:stone e:dirt w:mundo` (resultado em menu ou chat, `-m` / `-c`). Acha também nomes antigos da mesma conta.
- **Rollback / restore / undo:** `/vp rollback u:nome t:1h r:20`, `/vp restore ...`, `/vp undo`, `-d` só conta. Carrega chunks de forma assíncrona e aplica dentro de um orçamento de ms por tick (não trava o servidor). Bloqueia rollback global sem `aurora.protect.global`.
- **Menus:** painel no `/aurora` (espiã) e botão AuroraProtect no menu de cada jogador, com rollback de 1h/6h/24h e confirmação.
- **Outros:** `/vp near [raio]`, `/vp purge t:30d` (com confirmação), `/vp status`, `retention-days` automático.
- Comandos: `/auroraprotect` (aliases `/vp`, `/co`, `/coreprotect`). **Remova o CoreProtect** do servidor para não conflitar.
- Banco: `plugins/AuroraModeracao/auroraprotect.db` (SQLite, gravação em lote em thread separada). Comandos de login/registro são ignorados por padrão (`ignored-commands`).
- Permissões: `aurora.protect.*` (`menu`, `inspect`, `lookup`, `rollback`, `global`, `purge`, `tp`, `status`, `ip`).

Limites: texto de placas, tipo de spawner e conteúdo de shulker não são restaurados; blocos que caem por gravidade e crescimento natural não são registrados.

## AuroraRestore (backup de inventário, estilo AxInventoryRestore)

Embutido no AuroraModeração, sem plugin extra nem AxAPI. Escrito do zero (inspirado nas funções do AxInventoryRestore, MIT, sem copiar o código).

- **Salva automaticamente:** morte, entrada, saída, troca de mundo, troca de modo de jogo, baú do Fim e um backup periódico (não grava se nada mudou). Cada backup guarda inventário completo (armadura e mão secundária), local e causa.
- **Menu:** `/vr view <jogador>` (ou botão "Backups de inventário" no menu do jogador) → categorias → lista → itens do backup. Funciona com jogadores offline para consulta.
- **Restaurar:** *Substituir* (troca tudo) ou *Adicionar* (devolve sem apagar nada; o que não couber cai no chão). O estado atual é salvo antes (categoria "Antes de restaurar"), então dá para desfazer.
- **Rápido:** `/vr latest <jogador> [categoria] [add]` restaura o último backup (padrão: morte).
- **Mais:** pegar cópia de um item (clique), teleportar até o local do backup, exportar tudo em shulker boxes, `/vr save`, `/vr saveall`, `/vr cleanup`, limite de backups por categoria e limpeza automática (`cleanup-after-days`).
- Comando: `/aurorarestore` (aliases `/vr`, `/invrestore`, `/inventoryrestore`, `/axir`). **Remova o AxInventoryRestore** para não conflitar.
- Banco: `plugins/AuroraModeracao/aurorarestore.db`. Permissões: `aurora.restore.*` (`view`, `restore`, `take`, `teleport`, `export`, `save`, `cleanup`, `dontsave`).

Não incluído: integração com Discord e com o AxShulkers, e busca de itens entre backups.

## Build
```
mvn clean package
```
O jar sai em `target/AuroraModeracao-2.1.0.jar`. Coloque em `plugins/` junto com o Simple Voice Chat (opcional).

## Arquivos
`config.yml` (regras) · `messages.yml` (todas as mensagens, MiniMessage) · `data.yml` (punições, vanish, freeze).

## Permissões principais
`aurora.admin` (tudo) · `aurora.menu` · `aurora.ban/ipban/unban/kick/mute/unmute/warn/history/banlist` · `aurora.vanish` / `.see` · `aurora.freeze` / `.bypass` · `aurora.invsee` / `.edit` / `.exempt` · `aurora.enderchest` · `aurora.broadcast` · `aurora.voice` / `.bypass` · `aurora.protection` / `.bypass` · `aurora.chat` · `aurora.notify` · `aurora.exempt` · `aurora.reload`

## Limites conhecidos
- Invsee só para jogadores **online** (editar inventário offline exige NBT/NMS).
- A lista de nomes no ping do servidor (hover) não esconde vanishados; apenas a contagem é ajustada.
- Anti-VPN usa ip-api.com (gratuito, limitado). Para detecção séria, use o Connection Guard junto.

## Origem dos itens

`/origem [jogador] [material]` (permissão `aurora.origem`).

## Cargos
Veja [PERMISSOES.md](PERMISSOES.md).
