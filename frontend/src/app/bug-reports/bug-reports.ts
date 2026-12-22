import { DOCUMENT } from "@angular/common";
import { HttpClient, httpResource } from "@angular/common/http";
import { Component, computed, inject } from "@angular/core";
import { RouterLink } from "@angular/router";
import { TranslocoDirective, TranslocoService } from "@jsverse/transloco";
import { firstValueFrom } from "rxjs";

import { AdminAction } from "../admin/action";
import { LanguageService } from "../shared/language";
import type { BugReport } from "./api";
import { reportedPage } from "./api";

const API = "/api/platform/bug-reports";

/**
 * The platform admin's Bug reports screen: every report sent from the footer, newest first, with
 * who sent it, from which page, on which version and browser. Each is deleted once dealt with.
 */
@Component({
  imports: [RouterLink, TranslocoDirective],
  selector: "app-bug-reports",
  styleUrl: "./bug-reports.css",
  templateUrl: "./bug-reports.html",
})
export class BugReportsPage {
  protected readonly language = inject(LanguageService);
  /** A report's page is a link only when it's on this site. */
  protected readonly reportedPage = reportedPage;
  protected readonly list = httpResource<BugReport[]>(() => API);
  protected readonly reports = computed(() =>
    this.list.hasValue() ? this.list.value() : []
  );

  readonly #http = inject(HttpClient);
  readonly #transloco = inject(TranslocoService);
  readonly #document = inject(DOCUMENT);

  protected readonly action = new AdminAction(() =>
    this.#transloco.translate("bugReports.failed")
  );

  /** Deletes a report after asking: it's gone for good. */
  protected async remove(report: BugReport): Promise<void> {
    if (
      !this.#document.defaultView?.confirm(
        this.#transloco.translate("bugReports.deleteConfirm")
      )
    ) {
      return;
    }

    await this.action.run(async () => {
      await firstValueFrom(this.#http.delete(`${API}/${report.id}`));
      this.list.reload();

      return this.#transloco.translate("bugReports.deleted");
    });
  }
}
