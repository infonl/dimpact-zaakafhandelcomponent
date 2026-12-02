/*
 * SPDX-FileCopyrightText: 2021 Atos, 2024-2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  CdkDrag,
  CdkDragDrop,
  CdkDragPlaceholder,
  CdkDropList,
  CdkDropListGroup,
  moveItemInArray,
  transferArrayItem,
} from "@angular/cdk/drag-drop";
import { NgClass } from "@angular/common";
import {
  AfterViewInit,
  Component,
  computed,
  effect,
  ElementRef,
  inject,
  OnDestroy,
  OnInit,
  signal,
  untracked,
  viewChild,
  viewChildren,
} from "@angular/core";
import { FormControl, ReactiveFormsModule } from "@angular/forms";
import { MatButton, MatIconButton } from "@angular/material/button";
import {
  MatCard,
  MatCardContent,
  MatCardHeader,
  MatCardTitle,
  MatCardTitleGroup,
} from "@angular/material/card";
import { MatDivider } from "@angular/material/divider";
import { MatIcon } from "@angular/material/icon";
import { MatMenu, MatMenuItem, MatMenuTrigger } from "@angular/material/menu";
import { MatSlideToggle } from "@angular/material/slide-toggle";
import { TranslatePipe } from "@ngx-translate/core";
import {
  injectIsFetching,
  injectMutation,
  injectQuery,
} from "@tanstack/angular-query-experimental";
import { GebruikersvoorkeurenService } from "../gebruikersvoorkeuren/gebruikersvoorkeuren.service";
import { trackControl } from "../shared/form/control-state";
import { I18nKeyPipe } from "../shared/pipes/i18n-key.pipe";
import { SessionStorageUtil } from "../shared/storage/session-storage.util";
import { GeneratedType } from "../shared/utils/generated-types";
import { SignaleringenService } from "../signaleringen.service";
import { InformatieobjectenCardComponent } from "./informatieobjecten-card/informatieobjecten-card.component";
import {
  DashboardCard,
  SignaleringDashboardCard,
} from "./model/dashboard-card";
import { DashboardCardId } from "./model/dashboard-card-id";
import { DashboardCardType } from "./model/dashboard-card-type";
import { TaakZoekenCardComponent } from "./taak-zoeken-card/taak-zoeken-card.component";
import { TakenCardComponent } from "./taken-card/taken-card.component";
import { ZaakWaarschuwingenCardComponent } from "./zaak-waarschuwingen-card/zaak-waarschuwingen-card.component";
import { ZaakZoekenCardComponent } from "./zaak-zoeken-card/zaak-zoeken-card.component";
import { ZakenCardComponent } from "./zaken-card/zaken-card.component";

@Component({
  templateUrl: "./dashboard.component.html",
  styleUrls: ["./dashboard.component.less"],
  standalone: true,
  imports: [
    I18nKeyPipe,
    NgClass,
    ReactiveFormsModule,
    CdkDropListGroup,
    CdkDropList,
    CdkDrag,
    CdkDragPlaceholder,
    MatSlideToggle,
    MatIconButton,
    MatButton,
    MatMenu,
    MatMenuItem,
    MatMenuTrigger,
    MatDivider,
    MatCard,
    MatCardHeader,
    MatCardTitle,
    MatCardTitleGroup,
    MatCardContent,
    MatIcon,
    TranslatePipe,
    InformatieobjectenCardComponent,
    TaakZoekenCardComponent,
    TakenCardComponent,
    ZaakWaarschuwingenCardComponent,
    ZaakZoekenCardComponent,
    ZakenCardComponent,
  ],
})
export class DashboardComponent implements OnInit, AfterViewInit, OnDestroy {
  readonly menuTrigger = viewChild(MatMenuTrigger);
  readonly cardElements = viewChildren<string, ElementRef<HTMLElement>>(
    "cardElement",
    { read: ElementRef },
  );

  private readonly fetchingCount = injectIsFetching();
  private readonly gebruikersvoorkeurenService = inject(
    GebruikersvoorkeurenService,
  );
  private readonly signaleringenService = inject(SignaleringenService);

  private readonly dashboardCardsQuery = injectQuery(() =>
    this.gebruikersvoorkeurenService.listDashboardCards(),
  );
  private readonly dashboardSignaleringTypenQuery = injectQuery(() =>
    this.signaleringenService.listDashboardSignaleringTypen(),
  );
  private readonly instellingen = computed(
    () => this.dashboardCardsQuery.data() ?? [],
  );
  private cardsPlaced = false;

  private resizeObserver?: ResizeObserver;
  private syncScheduled = false;
  private suppressObserverUntil = 0;
  private pendingSyncTimer?: ReturnType<typeof setTimeout>;
  private readonly deleteDashboardCardMutation = injectMutation(() =>
    this.gebruikersvoorkeurenService.deleteDashboardCard(),
  );
  private readonly updateDashboardCardsMutation = injectMutation(() =>
    this.gebruikersvoorkeurenService.updateDashboardCards(),
  );
  private readonly addDashboardCardMutation = injectMutation(() =>
    this.gebruikersvoorkeurenService.addDashboardCard(),
  );
  private static readonly TRANSITION_DURATION_MS = 200;
  // Must match the `@media (max-width: 1200px)` breakpoint in the .less file
  // where cards stack into a single column.
  private static readonly STACK_LAYOUT_MEDIA_QUERY = "(max-width: 1200px)";

  /** all cards that may be put on the dashboard */
  private cards = [
    new DashboardCard(
      DashboardCardId.MIJN_TAKEN,
      DashboardCardType.TAAK_ZOEKEN,
    ),
    new SignaleringDashboardCard(
      DashboardCardId.MIJN_TAKEN_NIEUW,
      DashboardCardType.TAKEN,
      "TAAK_OP_NAAM",
    ),
    new DashboardCard(
      DashboardCardId.MIJN_ZAKEN,
      DashboardCardType.ZAAK_ZOEKEN,
    ),
    new SignaleringDashboardCard(
      DashboardCardId.MIJN_ZAKEN_NIEUW,
      DashboardCardType.ZAKEN,
      "ZAAK_OP_NAAM",
    ),
    new SignaleringDashboardCard(
      DashboardCardId.MIJN_DOCUMENTEN_NIEUW,
      DashboardCardType.ZAKEN,
      "ZAAK_DOCUMENT_TOEGEVOEGD",
    ),
    new SignaleringDashboardCard(
      DashboardCardId.MIJN_ZAKEN_WAARSCHUWING,
      DashboardCardType.ZAAK_WAARSCHUWINGEN,
      "ZAAK_VERLOPEND",
    ),
  ];

  dashboardCardType = DashboardCardType;
  protected readonly isSignaleringCard = (
    card: DashboardCard,
  ): card is SignaleringDashboardCard =>
    card instanceof SignaleringDashboardCard;
  editMode = new FormControl(false);
  private readonly readEditMode = trackControl(signal(this.editMode));
  protected readonly isEditMode = this.readEditMode(
    (editMode) => editMode.value,
  );

  readonly grid = signal<Array<DashboardCard[]>>([]); // cards that are on the dashboard
  readonly columnsInDashboard = computed(() =>
    this.grid().reduce(
      (count, column) => count + (column.length > 0 ? 1 : 0),
      0,
    ),
  );
  readonly available = computed(() =>
    this.cards.filter((card) => this.isAvailable(card)),
  ); // cards that are not on the dashboard
  readonly showHint = computed(
    () => this.available().length === this.cards.length,
  );

  constructor() {
    this.addColumns(SessionStorageUtil.getItem("dashboardWidth", 3));
    effect(() => {
      const dashboardInstellingen = this.dashboardCardsQuery.data();
      const signaleringInstellingen =
        this.dashboardSignaleringTypenQuery.data();
      if (!dashboardInstellingen || !signaleringInstellingen) return;
      if (
        this.dashboardCardsQuery.isFetching() ||
        this.dashboardSignaleringTypenQuery.isFetching()
      )
        return;
      if (this.cardsPlaced) return;
      this.cardsPlaced = true;
      untracked(() =>
        this.placeCards(dashboardInstellingen, [...signaleringInstellingen]),
      );
    });
    effect(() => {
      this.cardElements();
      this.observeCards();
    });
    effect(() => {
      if (this.fetchingCount() === 0) {
        this.scheduleRowSync();
      }
    });
  }

  ngOnInit() {
    this.signaleringenService.markDashboardOpened();
  }

  private readonly onWindowResize = () => this.scheduleRowSync();

  ngAfterViewInit() {
    this.resizeObserver = new ResizeObserver(() => {
      const now = performance.now();
      if (now < this.suppressObserverUntil) {
        // A real size change (e.g. a card finished loading) happened while we
        // were suppressing observer feedback from our own min-height writes.
        // Schedule a sync once the suppression window ends so we don't drop it.
        if (this.pendingSyncTimer) return;
        this.pendingSyncTimer = setTimeout(() => {
          this.pendingSyncTimer = undefined;
          this.scheduleRowSync();
        }, this.suppressObserverUntil - now);
        return;
      }
      this.scheduleRowSync();
    });
    this.observeCards();
    window.addEventListener("resize", this.onWindowResize);
  }

  ngOnDestroy() {
    this.resizeObserver?.disconnect();
    if (this.pendingSyncTimer) clearTimeout(this.pendingSyncTimer);
    window.removeEventListener("resize", this.onWindowResize);
  }

  private observeCards() {
    if (!this.resizeObserver) return;
    const { resizeObserver } = this;
    resizeObserver.disconnect();
    this.cardElements().forEach((ref) =>
      resizeObserver.observe(ref.nativeElement),
    );
    this.scheduleRowSync();
  }

  private scheduleRowSync() {
    if (this.syncScheduled) return;
    this.syncScheduled = true;
    requestAnimationFrame(() => {
      this.syncScheduled = false;
      this.syncRowHeights();
    });
  }

  private isStackedLayout() {
    return window.matchMedia(DashboardComponent.STACK_LAYOUT_MEDIA_QUERY)
      .matches;
  }

  private syncRowHeights() {
    // Suppress row height synchronization while global loading is active.
    // This prevents the layout from prematurely measuring empty cards and jumping once data populates.
    if (this.fetchingCount() > 0) {
      return;
    }

    const elements = this.cardElements().map((r) => r.nativeElement);

    if (this.isStackedLayout()) {
      elements.forEach((element) => (element.style.minHeight = ""));
      return;
    }

    const previousMins = elements.map((element) => element.style.minHeight);

    // Disable transitions while we briefly reset min-height to read each
    // card's natural content height.
    elements.forEach((element) =>
      element.classList.add("dashboard-card--measuring"),
    );
    elements.forEach((element) => (element.style.minHeight = "0px"));

    this.suppressObserverUntil =
      performance.now() + DashboardComponent.TRANSITION_DURATION_MS;

    const rendered: { row: number; element: HTMLElement }[] = [];
    let idx = 0;
    for (const column of this.grid()) {
      if (!this.editMode.value && column.length === 0) continue;
      for (let r = 0; r < column.length && idx < elements.length; r++) {
        rendered.push({ row: r, element: elements[idx++] });
      }
    }

    const rowMax = new Map<number, number>();
    rendered.forEach(({ row, element }) => {
      const rowHeight = element.getBoundingClientRect().height;
      rowMax.set(row, Math.max(rowMax.get(row) ?? 0, rowHeight));
    });

    // Restore previous min-heights before re-enabling transitions and committing
    // them via a forced layout, so the browser's transition starting point is
    // the actual previous value.
    elements.forEach(
      (element, i) => (element.style.minHeight = previousMins[i]),
    );
    void elements[0]?.offsetHeight;
    elements.forEach((element) =>
      element.classList.remove("dashboard-card--measuring"),
    );

    rendered.forEach(({ row, element }) => {
      const rowHeight = rowMax.get(row);
      if (rowHeight !== undefined) element.style.minHeight = `${rowHeight}px`;
    });
  }

  private addColumns(width: number) {
    this.grid.update((grid) => [
      ...grid,
      ...Array.from({ length: Math.max(0, width - grid.length) }, () => []),
    ]);
  }

  private placeCards(
    dashboardInstellingen: GeneratedType<"RestDashboardCardInstelling">[],
    signaleringInstellingen: GeneratedType<"Type">[],
  ) {
    this.addExistingCards(dashboardInstellingen, signaleringInstellingen);
    this.addNewCards(signaleringInstellingen);
    this.updateWidth();
  }

  // add configured cards (except when disabled by corresponding signaleringen settings)
  private addExistingCards(
    dashboardInstellingen: GeneratedType<"RestDashboardCardInstelling">[],
    signaleringenInstellingen: GeneratedType<"Type">[],
  ) {
    dashboardInstellingen.forEach((instelling) => {
      const card = this.cards.find((c) => c.id === instelling.cardId);
      if (!card) return;
      if (card.signaleringType === undefined) {
        this.putCard(card, instelling.column ?? undefined);
        return;
      }
      const i = signaleringenInstellingen.indexOf(card.signaleringType);
      if (i < 0) return;
      this.putCard(card, instelling.column ?? undefined);
      signaleringenInstellingen.splice(i, 1);
    });
  }

  // add unconfigured cards (when enabled by the corresponding signaleringen settings)
  private addNewCards(signaleringenInstellingen: GeneratedType<"Type">[]) {
    signaleringenInstellingen.forEach((signaleringType) => {
      const card = this.cards.find(
        (c) => c.signaleringType === signaleringType,
      );
      if (!card) return;
      this.addCard(card);
    });
  }

  // find a good position for a new card
  private addCard(card: DashboardCard) {
    const grid = this.grid();
    let shortest = 0;
    grid.forEach((_column, idx) => {
      if (grid[idx].length < grid[shortest].length) {
        shortest = idx;
      }
    });
    return this.putCard(card, shortest);
  }

  private putCard(card: DashboardCard, column = 0) {
    return new Position(column, this.grid()[column].push(card) - 1);
  }

  private updateWidth() {
    this.grid.update((grid) => [...grid]);
    this.scheduleRowSync();
  }

  private isAvailable(card: DashboardCard) {
    return !this.grid().some((column) =>
      column.some((row) => row.id === card.id),
    );
  }

  move(event: CdkDragDrop<DashboardCard[]>) {
    const sameColumn = event.previousContainer.data === event.container.data;
    const sameRow = event.previousIndex === event.currentIndex;
    if (sameColumn && sameRow) return;
    if (sameColumn) {
      moveItemInArray(
        event.container.data,
        event.previousIndex,
        event.currentIndex,
      );
    } else {
      transferArrayItem(
        event.previousContainer.data,
        event.container.data,
        event.previousIndex,
        event.currentIndex,
      );
    }
    this.saveCards();
    this.updateWidth();
  }

  hint() {
    this.editMode.setValue(true);
    setTimeout(() => {
      this.menuTrigger()?.openMenu();
    }, 666);
  }

  add(card: DashboardCard) {
    const position = this.addCard(card);
    this.saveCard(card, position.column, position.row);
    this.updateWidth();
  }

  delete(card: DashboardCard) {
    const grid = this.grid();
    const columnIndex = grid.findIndex((column) =>
      column.some((c) => c.id === card.id),
    );
    if (columnIndex === -1) return;
    const rowIndex = grid[columnIndex].findIndex((c) => c.id === card.id);
    if (rowIndex === -1) return;
    grid[columnIndex].splice(rowIndex, 1);
    this.deleteCard(card);
    this.updateWidth();
  }

  private saveCards() {
    this.updateDashboardCardsMutation.mutate(this.getInstellingen());
  }

  private saveCard(card: DashboardCard, column: number, row: number) {
    this.addDashboardCardMutation.mutate(
      this.getInstellingAt(card, column, row),
    );
  }

  private deleteCard(card: DashboardCard) {
    this.deleteDashboardCardMutation.mutate(this.getInstelling(card));
  }

  private getInstellingen() {
    return this.grid().flatMap((rows, column) =>
      rows.map((row, rowIndex) => this.getInstellingAt(row, column, rowIndex)),
    );
  }

  private getInstellingAt(card: DashboardCard, column: number, row: number) {
    const instelling = this.getInstelling(card);
    instelling.column = column;
    instelling.row = row;
    return instelling;
  }

  private getInstelling(card: DashboardCard) {
    const existing = this.instellingen().find(
      (inst) => inst.cardId === card.id,
    );
    if (existing) {
      return { ...existing, signaleringType: card.signaleringType };
    }
    return {
      cardId: card.id,
      signaleringType: card.signaleringType,
      // Add other required properties with default values if needed
    } satisfies GeneratedType<"RestDashboardCardInstelling">;
  }
}

class Position {
  constructor(
    public column: number,
    public row: number,
  ) {}
}
