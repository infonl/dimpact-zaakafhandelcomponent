/*
 * SPDX-FileCopyrightText: 2021 - 2022 Atos, 2024-2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  AfterViewInit,
  Component,
  computed,
  effect,
  inject,
  OnDestroy,
  signal,
  untracked,
  viewChild,
} from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import { MatDialog } from "@angular/material/dialog";
import {
  MatSidenav,
  MatSidenavContainer,
  MatSidenavModule,
} from "@angular/material/sidenav";
import { ActivatedRoute } from "@angular/router";
import { injectQuery, QueryClient } from "@tanstack/angular-query-experimental";
import { PolicyService } from "src/app/policy/policy.service";
import { ZaakafhandelParametersService } from "../../admin/zaakafhandel-parameters.service";
import { BagZoekComponent } from "../../bag/bag-zoek/bag-zoek.component";
import { BAGService } from "../../bag/bag.service";
import { UtilService } from "../../core/service/util.service";
import { IdentityService } from "../../identity/identity.service";
import { InformatieObjectAddComponent } from "../../informatie-objecten/informatie-object-add/informatie-object-add.component";
import { InformatieObjectCreateAttendedComponent } from "../../informatie-objecten/informatie-object-create-attended/informatie-object-create-attended.component";
import { InformatieObjectLinkComponent } from "../../informatie-objecten/informatie-object-link/informatie-object-link.component";
import { InformatieObjectVerzendenComponent } from "../../informatie-objecten/informatie-object-verzenden/informatie-object-verzenden.component";
import { KlantKoppelComponent } from "../../klanten/koppel/klanten/klant-koppel/klant-koppel.component";
import { KlantGegevens } from "../../klanten/model/klanten/klant-gegevens";
import { ViewResourceUtil } from "../../locatie/view-resource.util";
import { MailCreateComponent } from "../../mail/mail-create/mail-create.component";
import { OntvangstbevestigingComponent } from "../../mail/ontvangstbevestiging/ontvangstbevestiging.component";
import { NotitiesComponent } from "../../notities/notities.component";
import { NotitieService } from "../../notities/notities.service";
import { HumanTaskDoComponent } from "../../plan-items/human-task-do/human-task-do.component";
import { PlanItemsService } from "../../plan-items/plan-items.service";
import { ActionsViewComponent } from "../../shared/abstract-view/actions-view-component";
import { detailExpand } from "../../shared/animations/animations";
import { injectMutation } from "../../shared/http/inject-mutation";
import { runMutation } from "../../shared/http/run-mutation";
import { runQuery } from "../../shared/http/run-query";
import { LOAD_PER_VISIT } from "../../shared/http/zac-query-client";
import { SideNavComponent } from "../../shared/side-nav/side-nav.component";
import { GeneratedType } from "../../shared/utils/generated-types";
import { BesluitCreateComponent } from "../besluit-create/besluit-create.component";
import { BesluitEditComponent } from "../besluit-edit/besluit-edit.component";
import { BesluitViewComponent } from "../besluit-view/besluit-view.component";
import { CaseDetailsEditComponent } from "../zaak-details-wijzigen/zaak-details-wijzigen.component";
import { ZaakDialogService } from "../zaak-dialog.service";
import { ZaakDocumentenComponent } from "../zaak-documenten/zaak-documenten.component";
import { ZaakLinkComponent } from "../zaak-link/zaak-link.component";
import { CaseLocationEditComponent } from "../zaak-locatie-wijzigen/zaak-locatie-wijzigen.component";
import { ZaakProcessFlowComponent } from "../zaak-process-flow/zaak-process-flow.component";
import { ZaakTakenComponent } from "../zaak-taken/zaak-taken.component";
import { ZaakdataComponent } from "../zaakdata/zaakdata.component";
import { ZaakspecifiekGeautoriseerdeMedewerkerToevoegenComponent } from "../zaakspecifiek-geautoriseerde-medewerker-toevoegen/zaakspecifiek-geautoriseerde-medewerker-toevoegen.component";
import { ZakenService } from "../zaken.service";
import { ZaakActionDialogsService } from "./services/zaak-action-dialogs.service";
import { ZaakBetrokkenenService } from "./services/zaak-betrokkenen.service";
import { ZaakSideActionService } from "./services/zaak-side-action.service";
import {
  buildZaakMenu,
  ZaakMenuHandlers,
} from "./utils/zaak-view-menu.builder";
import {
  allowBedrijf,
  allowPersoon,
  showBetrokkeneKoppelingen,
} from "./utils/zaak-view.predicates";
import { ZaakDetailsCardComponent } from "./zaak-details-card/zaak-details-card.component";
import { ZaakInitiatorPanelComponent } from "./zaak-initiator-panel/zaak-initiator-panel.component";

@Component({
  templateUrl: "./zaak-view.component.html",
  animations: [detailExpand],
  standalone: true,
  imports: [
    MatSidenavModule,
    BagZoekComponent,
    BesluitCreateComponent,
    BesluitEditComponent,
    BesluitViewComponent,
    CaseDetailsEditComponent,
    CaseLocationEditComponent,
    ZaakspecifiekGeautoriseerdeMedewerkerToevoegenComponent,
    HumanTaskDoComponent,
    InformatieObjectAddComponent,
    InformatieObjectCreateAttendedComponent,
    InformatieObjectLinkComponent,
    InformatieObjectVerzendenComponent,
    KlantKoppelComponent,
    MailCreateComponent,
    NotitiesComponent,
    OntvangstbevestigingComponent,
    SideNavComponent,
    ZaakDetailsCardComponent,
    ZaakDocumentenComponent,
    ZaakInitiatorPanelComponent,
    ZaakLinkComponent,
    ZaakProcessFlowComponent,
    ZaakTakenComponent,
    ZaakdataComponent,
  ],
  providers: [
    ZaakSideActionService,
    ZaakActionDialogsService,
    ZaakBetrokkenenService,
  ],
})
export class ZaakViewComponent
  extends ActionsViewComponent
  implements AfterViewInit, OnDestroy
{
  private readonly zakenService = inject(ZakenService);
  private readonly identityService = inject(IdentityService);
  private readonly planItemsService = inject(PlanItemsService);
  private readonly zaakafhandelParametersService = inject(
    ZaakafhandelParametersService,
  );
  private readonly route = inject(ActivatedRoute);
  private readonly utilService = inject(UtilService);
  private readonly dialog = inject(MatDialog);
  private readonly bagService = inject(BAGService);
  private readonly policyService = inject(PolicyService);
  private readonly zaakDialogService = inject(ZaakDialogService);
  private readonly notitieService = inject(NotitieService);
  protected readonly sideActions = inject(ZaakSideActionService);
  protected readonly dialogs = inject(ZaakActionDialogsService);

  private readonly queryClient = inject(QueryClient);
  private readonly betrokkenenService = inject(ZaakBetrokkenenService);

  private readonly zaakUuid = signal<string | undefined>(undefined);

  private readonly zaakQuery = injectQuery(() => {
    const uuid = this.zaakUuid();
    return {
      ...this.zakenService.readZaakQuery(uuid ?? ""),
      enabled: Boolean(uuid),
    };
  });

  get zaak(): GeneratedType<"RestZaak"> {
    return this.zaakQuery.data()!;
  }

  private readonly opschortingQuery = injectQuery(() => {
    const zaak = this.zaakQuery.data();
    return {
      ...this.zakenService.readOpschortingZaak(zaak?.uuid ?? ""),
      enabled: zaak?.isOpgeschort === true,
    };
  });

  protected readonly opschorting = computed(() =>
    this.zaakQuery.data()?.isOpgeschort
      ? this.opschortingQuery.data()
      : undefined,
  );

  private readonly userEventListenerPlanItemsQuery = injectQuery(() => {
    const uuid = this.zaakUuid();
    return {
      ...this.planItemsService.listUserEventListenerPlanItemsQuery(uuid ?? ""),
      enabled: Boolean(uuid),
    };
  });

  private readonly humanTaskPlanItemsQuery = injectQuery(() => {
    const uuid = this.zaakUuid();
    return {
      ...this.planItemsService.listHumanTaskPlanItemsQuery(uuid ?? ""),
      enabled: Boolean(uuid),
    };
  });

  protected readonly menu = computed(() => {
    const zaak = this.zaakQuery.data();
    if (!zaak) return [];

    const userEventListener = this.userEventListenerPlanItemsQuery.data();
    const humanTask = this.humanTaskPlanItemsQuery.data();
    const planItems =
      userEventListener && humanTask ? { userEventListener, humanTask } : null;

    return buildZaakMenu(
      zaak,
      planItems,
      this.menuHandlers,
      this.dialogs,
      this.hasBrpSearchRight(),
      this.zaak.isZaakdataGearchiveerd!,
      this.mayViewNotities() ? (this.notitiesQuery.data()?.length ?? 0) : null,
    );
  });

  private readonly bagObjectenQuery = injectQuery(() => {
    const uuid = this.zaakUuid();
    return {
      ...this.bagService.list(uuid ?? ""),
      enabled: Boolean(uuid),
    };
  });

  protected readonly bagObjecten = computed(
    () => this.bagObjectenQuery.data() ?? [],
  );

  protected readonly gekoppeldeBagObjecten = computed(() =>
    this.bagObjecten().flatMap(({ zaakobject }) =>
      zaakobject ? [zaakobject] : [],
    ),
  );
  readonly teWijzigenBesluit = signal<GeneratedType<"RestBesluit"> | null>(
    null,
  );
  readonly documentToMove = signal<Partial<
    GeneratedType<"RestEnkelvoudigInformatieobject">
  > | null>(null);

  viewInitialized = signal(false);

  readonly actionsSidenav = viewChild.required<MatSidenav>("actionsSidenav");
  readonly sideNavContainer =
    viewChild.required<MatSidenavContainer>("sideNavContainer");

  readonly zaakDocumentenComponent =
    viewChild.required<ZaakDocumentenComponent>("zaakDocumentenComponent");

  protected readonly loggedInUser = injectQuery(() =>
    this.identityService.readLoggedInUser(),
  );

  protected readonly brpRechtenQuery = injectQuery(() =>
    this.policyService.readBrpRechten(),
  );

  protected readonly notitieRechtenQuery = injectQuery(() =>
    this.policyService.readNotitieRechten(),
  );

  private readonly mayViewNotities = computed(() => {
    const notitieRechten = this.notitieRechtenQuery.data();
    return Boolean(notitieRechten?.canLezen || notitieRechten?.canWijzigen);
  });

  private readonly notitiesQuery = injectQuery(() => {
    const uuid = this.zaakUuid();
    return {
      ...this.notitieService.listNotities(uuid ?? ""),
      enabled: Boolean(uuid) && this.mayViewNotities(),
    };
  });

  protected readonly betrokkenenQuery = injectQuery(() =>
    this.zakenService.listBetrokkenenVoorZaakQuery(this.zaak.uuid),
  );

  private readonly createBagObjectMutation = injectMutation(
    () => this.bagService.create(),
    {
      onSuccess: () => {
        this.utilService.openSnackbar("msg.bag-object.gekoppeld");
      },
    },
  );

  constructor() {
    super();
    this.route.data.pipe(takeUntilDestroyed()).subscribe((data) => {
      const zaak = data["zaak"] as GeneratedType<"RestZaak">;
      this.zakenService.cacheZaak(zaak);
      this.zaakUuid.set(zaak.uuid);
    });

    effect(() => {
      const zaak = this.zaakQuery.data();
      if (!zaak) return;
      ViewResourceUtil.actieveZaak = zaak;
    });

    effect(() => {
      this.menu();
      if (!this.viewInitialized()) return;
      untracked(() => this.updateMargins());
    });
  }

  ngAfterViewInit() {
    this.sideActions.register(this.actionsSidenav());
    this.viewInitialized.set(true);
  }

  ngOnDestroy() {
    super.ngOnDestroy();
    ViewResourceUtil.actieveZaak = null;
  }

  private readonly menuHandlers: ZaakMenuHandlers = {
    openSideAction: () => this.sideActions.open(),
    startHumanTask: (planItem) => this.startHumanTaskPlanItem(planItem),
  };

  private startHumanTaskPlanItem(planItem: GeneratedType<"RestPlanItem">) {
    const actiefPlanItem = this.sideActions.actiefPlanItem();
    if (!actiefPlanItem || actiefPlanItem.id !== planItem.id) {
      this.sideActions.clear();
      runQuery(this.queryClient, {
        ...this.planItemsService.readHumanTaskPlanItem(planItem.id),
        ...LOAD_PER_VISIT,
      }).subscribe((planItem) => {
        this.sideActions.actiefPlanItem.set(planItem);
        this.sideActions.open(planItem.naam);
      });
      return;
    }
    this.sideActions.open(planItem.naam);
  }

  public updateZaak() {
    this.zakenService.invalidateZaak(this.zaak.uuid);
  }

  protected editCaseDetails() {
    if (this.zaak.rechten.canWijzigen || this.zaak.rechten.canToekennen) {
      this.sideActions.open("actie.zaak.wijzigen");
    }
  }

  protected editLocationDetails() {
    if (this.zaak.rechten.canWijzigen) {
      this.sideActions.open("actie.zaak.locatie.koppelen");
    }
  }

  protected addOrEditZaakInitiator() {
    this.sideActions.open("actie.initiator.koppelen");
  }

  protected initiatorGeselecteerd(
    initiator: GeneratedType<"RestPersoon" | "RestBedrijf">,
  ) {
    this.betrokkenenService.initiatorGeselecteerd(this.zaak, initiator);
  }

  protected deleteInitiator() {
    this.betrokkenenService.deleteInitiator(this.zaak);
  }

  protected betrokkeneGeselecteerd(klantgegevens: KlantGegevens) {
    this.betrokkenenService.betrokkeneGeselecteerd(this.zaak, klantgegevens);
  }

  protected adresGeselecteerd(bagObject: GeneratedType<"RestBagObject">) {
    this.createBagObjectMutation.mutate({
      zaakUuid: this.zaak.uuid,
      zaakobject: bagObject,
    });
  }

  protected documentCreated() {
    this.sideActions.reset();
    this.updateZaak();
  }

  protected startZaakOntkoppelenDialog(
    gerelateerdeZaak: GeneratedType<"RestGerelateerdeZaak">,
  ) {
    this.dialogs.openZaakOntkoppelen(this.zaak, gerelateerdeZaak);
  }

  protected besluitWijzigen($event: GeneratedType<"RestBesluit">) {
    this.teWijzigenBesluit.set($event);
    this.sideActions.open("actie.besluit.wijzigen");
  }

  protected documentMoveToCase(
    $event: Partial<GeneratedType<"RestEnkelvoudigInformatieobject">>,
  ) {
    this.documentToMove.set($event);
    this.sideActions.open("actie.document.verplaatsen");
  }

  protected bagObjectVerwijderen(
    bagObjectGegevens: GeneratedType<"RestBagObjectGegevens">,
  ) {
    const bagObject = bagObjectGegevens.zaakobject;
    this.zaakDialogService
      .openVerwijderBagObject(bagObject?.omschrijving, (reden) =>
        runMutation(this.queryClient, this.bagService.delete(), {
          redenWijzigen: reden,
          bagObject,
          uuid: bagObjectGegevens.uuid,
          zaakUuid: this.zaak.uuid,
        }),
      )
      .afterClosed()
      .subscribe((result) => {
        this.sideActions.clear();
        if (!result) return;

        this.utilService.openSnackbar("msg.bag-object.ontkoppelen.uitgevoerd", {
          omschrijving: bagObject?.omschrijving,
        });
      });
  }

  protected async menuItemChanged(event: string | null) {
    this.sideActions.activeAction.set(event);
  }

  protected allowBedrijf() {
    return allowBedrijf(this.zaak);
  }

  protected allowPersoon() {
    return allowPersoon(this.zaak, this.hasBrpSearchRight());
  }

  protected showBetrokkeneKoppelingen() {
    return showBetrokkeneKoppelingen(
      this.zaak,
      this.betrokkenenQuery.data()?.length ?? 0,
    );
  }

  protected hasBrpSearchRight() {
    return Boolean(this.brpRechtenQuery.data()?.canZoeken);
  }
}
