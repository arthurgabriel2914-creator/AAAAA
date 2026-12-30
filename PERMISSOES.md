# Permissões por cargo (AuroraModeração)

Use com LuckPerms. Cada cargo herda o anterior.

```
/lp creategroup ajudante
/lp group ajudante permission set aurora.grupo.ajudante true
/lp creategroup moderador
/lp group moderador permission set aurora.grupo.moderador true
/lp creategroup smod
/lp group smod permission set aurora.grupo.smod true
/lp creategroup admin
/lp group admin permission set aurora.grupo.admin true
/lp user <nick> parent add ajudante
```

Não dê `aurora.*` nem `aurora.admin` para a equipe: isso ignora a hierarquia de punição.

## Ajudante

- `aurora.cmd.seen`
- `aurora.cmd.ping`
- `aurora.suporte.admin`
- `aurora.suporte.tp`
- `aurora.suporte.logs`
- `minecraft.command.teleport`
- `aurora.menu`
- `aurora.staffchat`
- `aurora.note`
- `aurora.history`
- `aurora.notify`
- `aurora.warn`
- `aurora.kick`
- `aurora.mute`
- `aurora.unmute`
- `aurora.origem`
- `aurora.protect.menu`
- `aurora.protect.inspect`
- `aurora.protect.lookup`
- `aurora.chat.slow`
- `aurora.limit.ajudante`

## Moderador (tudo de ajudante +)

- `aurora.cmd.whois`
- `aurora.cmd.near`
- `aurora.cmd.heal`
- `aurora.cmd.feed`
- `aurora.cmd.fly`
- `aurora.cmd.gm`
- `aurora.cmd.tphere`
- `aurora.suporte.puxar`
- `minecraft.command.gamemode`
- `aurora.staff`
- `aurora.vanish`
- `aurora.vanish.see`
- `aurora.freeze`
- `aurora.invsee`
- `aurora.enderchest`
- `aurora.ban`
- `aurora.unban`
- `aurora.alts`
- `aurora.banlist`
- `aurora.punish.offline`
- `aurora.silent`
- `aurora.chat.clear`
- `aurora.chat.lock`
- `aurora.voice.mute`
- `aurora.protect.tp`
- `aurora.protect.status`
- `aurora.restore.view`
- `aurora.protection.bypass`
- `aurora.limit.moderador`

## Smod (tudo de moderador +)

- `aurora.cmd.flyspeed`
- `aurora.cmd.walkspeed`
- `aurora.cmd.god`
- `aurora.cmd.speed`
- `aurora.cmd.others`
- `aurora.suporte.others`
- `minecraft.command.time`
- `minecraft.command.weather`
- `minecraft.command.effect`
- `aurora.unban.others`
- `aurora.unmute.others`
- `aurora.invsee.edit`
- `aurora.note.remove`
- `aurora.broadcast`
- `aurora.broadcast.title`
- `aurora.vanish.pickup`
- `aurora.vanish.fake`
- `aurora.vanish.invisible`
- `aurora.voice.muteall`
- `aurora.voice.broadcast`
- `aurora.voice.bypass`
- `aurora.lockdown`
- `aurora.protect.rollback`
- `aurora.restore.restore`
- `aurora.restore.save`
- `aurora.restore.teleport`
- `aurora.limit.smod`

## Admin (tudo de smod +)

- `minecraft.command.give`
- `minecraft.command.enchant`
- `minecraft.command.clear`
- `minecraft.command.selector`
- `aurora.ipban`
- `aurora.protect.global`
- `aurora.protect.purge`
- `aurora.protect.ip`
- `aurora.restore.take`
- `aurora.restore.export`
- `aurora.restore.cleanup`
- `aurora.protection`
- `aurora.freeze.bypass`
- `aurora.reload`
- `aurora.limit.bypass`

## Suporte

Jogadores (`aurora.suporte`, liberado para todos): `/suporte <motivo>`, `/suporte responder <msg>`, `/suporte cancelar`.

Staff: `/suporteadmin` (menu) ou `/suporteadmin ver|assumir|liberar|tp|puxar|perguntar|fechar|historico <id>` e `/suporteadmin logs`.

Os comandos `minecraft.command.*` são do próprio Minecraft e não respeitam a hierarquia de cargos.
