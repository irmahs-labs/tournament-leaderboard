import { HttpClient } from "@angular/common/http";
import { Component, inject, signal } from "@angular/core";
import { ActivatedRoute, RouterLink } from "@angular/router";
import { TranslocoDirective, TranslocoService } from "@jsverse/transloco";
import { firstValueFrom } from "rxjs";

import { AdminAction } from "../admin/action";
import { MAX_MESSAGE, reportedPage } from "./api";

/**
 * Report a bug, from the footer: what went wrong, sent with the page it happened on. The server
 * adds who sent it, the version running and the browser. Signed in only.
 */
@Component({
  imports: [RouterLink, TranslocoDirective],
  selector: "app-report-bug",
  styleUrl: "./report-bug.css",
  templateUrl: "./report-bug.html",
})
export class ReportBugPage {
  /** The page they were on when they opened the form. */
  protected readonly page = reportedPage(
    inject(ActivatedRoute).snapshot.queryParamMap.get("from")
  );
  protected readonly maxMessage = MAX_MESSAGE;
  /** Set once the report went through: the form gives way to a thank-you. */
  protected readonly sent = signal(false);

  readonly #http = inject(HttpClient);
  readonly #transloco = inject(TranslocoService);

  protected readonly action = new AdminAction((status) =>
    this.#transloco.translate(
      status === 429 ? "bugReport.tooMany" : "bugReport.failed"
    )
  );

  protected async send(message: string): Promise<void> {
    if (message.trim() === "") {
      this.action.refuse(this.#transloco.translate("bugReport.empty"));

      return;
    }

    const ok = await this.action.run(async () => {
      await firstValueFrom(
        this.#http.post("/api/bug-reports", { message, page: this.page })
      );

      return this.#transloco.translate("bugReport.thanks");
    });

    if (ok) {
      this.sent.set(true);
    }
  }
}
