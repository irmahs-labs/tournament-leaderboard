import { DOCUMENT } from "@angular/common";
import { HttpClient, httpResource } from "@angular/common/http";
import { Component, computed, inject, signal } from "@angular/core";
import { TranslocoDirective, TranslocoService } from "@jsverse/transloco";
import type { Observable } from "rxjs";
import { firstValueFrom } from "rxjs";

import { CurrentSeason } from "../../results/current-season";
import { LanguageService } from "../../shared/language";
import { RankPill } from "../../shared/rank-pill";
import { isRiotId, RiotId, splitRiotId } from "../../shared/riot-id";
import { SessionService } from "../../shared/session";
import { AdminAction } from "../action";
import type { AdminPlayer, Alias, PlayerInput, RankOption } from "../api";

/** A player's aliases as one line: "Bram, bramblebush". */
export const aliasesText = (aliases: readonly Alias[]): string =>
  aliases.map((alias) => alias.alias).join(", ");

/**
 * The aliases typed in a line, separated by commas: each once, ignoring case, and never the Riot
 * ID itself. A name the player already had keeps its kind, so previous Riot IDs stay marked as
 * such; a new one is a nickname.
 */
export const aliasesFrom = (
  text: string,
  previous: readonly Alias[],
  riotId: string
): Alias[] => {
  const kinds = new Map(
    previous.map((alias) => [alias.alias.toLowerCase(), alias.kind])
  );

  const seen = new Set([riotId.trim().toLowerCase()]);
  const aliases: Alias[] = [];

  for (const part of text.split(",")) {
    const alias = part.trim();
    const key = alias.toLowerCase();

    if (alias && !seen.has(key)) {
      seen.add(key);
      aliases.push({ alias, kind: kinds.get(key) ?? "NICKNAME" });
    }
  }

  return aliases;
};

/** What a form or a row typed, before it becomes a request. */
export interface PlayerFields {
  riotId: string;
  discord: string;
  aliases: string;
  rank: string;
  /** The Google email typed in advance; empty for none. */
  email: string;
}

/** The request for a player's fields; `previous` is the player being edited, if any. */
export const inputFrom = (
  fields: PlayerFields,
  previous: AdminPlayer | null
): PlayerInput => {
  const riotId = fields.riotId.trim();
  const rankId = Number(fields.rank);

  return {
    aliases: aliasesFrom(fields.aliases, previous?.aliases ?? [], riotId),
    discordUsername: fields.discord.trim() || null,
    expectedEmail: fields.email.trim() || null,
    rankId: fields.rank && Number.isInteger(rankId) ? rankId : null,
    riotId,
  };
};

/**
 * The organisation's players: add one, search them, and edit a player's Riot ID, Discord
 * username, aliases and rank. Only a platform admin deletes a player, and only one who never
 * played, so past results stay intact.
 */
@Component({
  imports: [RankPill, RiotId, TranslocoDirective],
  selector: "app-players-admin",
  styleUrl: "./players.css",
  templateUrl: "./players.html",
})
export class PlayersAdminPage {
  protected readonly current = inject(CurrentSeason);
  protected readonly language = inject(LanguageService);

  protected readonly query = signal("");

  protected readonly players = httpResource<AdminPlayer[]>(() => {
    const api = this.#api();

    return api ? { params: { q: this.query() }, url: api } : undefined;
  });

  readonly #ranks = httpResource<RankOption[]>(() => "/api/ranks");

  /** The ranks to pick from; none until they arrive. */
  protected readonly ranks = computed(() =>
    this.#ranks.hasValue() ? this.#ranks.value() : []
  );

  protected readonly count = computed(() =>
    this.players.hasValue() ? this.players.value().length : 0
  );

  /** The player whose row is open for editing. */
  protected readonly editing = signal<string | null>(null);

  readonly #action = new AdminAction((status) =>
    this.#transloco.translate(
      {
        400: "adminPlayers.invalid",
        403: "adminPlayers.ownEmail",
        409: "adminPlayers.taken",
      }[status] ?? "adminPlayers.failed"
    )
  );

  protected readonly busy = this.#action.busy;
  protected readonly outcome = this.#action.outcome;

  protected readonly aliasesText = aliasesText;

  readonly #http = inject(HttpClient);
  readonly #transloco = inject(TranslocoService);
  readonly #document = inject(DOCUMENT);
  readonly #session = inject(SessionService);

  /** Whether the signed-in person runs the platform, and so can delete a player who never played. */
  protected readonly platformAdmin = computed(
    () => this.#session.me()?.platformAdmin ?? false
  );

  readonly #api = computed(() => {
    const admin = this.current.adminApi();

    return admin ? `${admin}/players` : undefined;
  });

  protected search(value: string): void {
    this.query.set(value.trim());
  }

  /** Adds the player the form describes; the form empties once it's done. */
  protected async add(event: Event, form: HTMLFormElement): Promise<void> {
    event.preventDefault();
    const data = new FormData(form);

    const field = (name: string): string => data.get(name)?.toString() ?? "";

    const input = inputFrom(
      {
        aliases: field("aliases"),
        discord: field("discord"),
        email: field("email"),
        rank: field("rank"),
        riotId: field("riotId"),
      },
      null
    );

    if (!isRiotId(input.riotId)) {
      this.#refuseRiotId();

      return;
    }

    const added = await this.#send(
      (api) => this.#http.post<AdminPlayer>(api, input),
      "adminPlayers.added"
    );

    if (added) {
      form.reset();
    }
  }

  /** Saves an edited row and closes it. */
  protected async save(
    player: AdminPlayer,
    fields: PlayerFields
  ): Promise<void> {
    // A changed Riot ID takes Riot's format; one left as it is stays, tag or not.
    const riotId = fields.riotId.trim();

    if (riotId !== player.riotId && !isRiotId(riotId)) {
      this.#refuseRiotId();

      return;
    }

    const saved = await this.#send(
      (api) =>
        this.#http.put<AdminPlayer>(
          `${api}/${encodeURIComponent(player.id)}`,
          inputFrom(fields, player)
        ),
      "adminPlayers.saved"
    );

    if (saved) {
      this.editing.set(null);
    }
  }

  /** Deletes a player who never played, after asking; platform admins only. */
  protected async remove(player: AdminPlayer): Promise<void> {
    const slug = this.current.organization()?.slug;
    const { name } = splitRiotId(player.riotId);

    if (
      !slug ||
      !this.#document.defaultView?.confirm(
        this.#transloco.translate("adminPlayers.deleteConfirm", { name })
      )
    ) {
      return;
    }

    await this.#action.run(
      async () => {
        await firstValueFrom(
          this.#http.delete(
            `/api/platform/organizations/${encodeURIComponent(slug)}/players/${encodeURIComponent(player.id)}`
          )
        );
        this.players.reload();

        return this.#transloco.translate("adminPlayers.deleted", { name });
      },
      (status) =>
        this.#transloco.translate(
          status === 409 ? "adminPlayers.playedSince" : "adminPlayers.failed"
        )
    );
  }

  #refuseRiotId(): void {
    this.#action.refuse(this.#transloco.translate("players.riotIdShape"));
  }

  /** Sends a new or changed player; `done` is the message for when it's saved. */
  async #send(
    request: (api: string) => Observable<AdminPlayer>,
    done: string
  ): Promise<boolean> {
    const api = this.#api();

    if (!api) {
      return false;
    }

    return await this.#action.run(async () => {
      const player = await firstValueFrom(request(api));
      this.players.reload();

      return this.#transloco.translate(done, {
        name: splitRiotId(player.riotId).name,
      });
    });
  }
}
