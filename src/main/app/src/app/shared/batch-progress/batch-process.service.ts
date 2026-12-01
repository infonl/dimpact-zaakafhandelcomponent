/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Injectable, computed, effect, inject, signal } from "@angular/core";
import { Subscription } from "rxjs";
import { ScreenEventStreamService } from "src/app/core/screen-events/screen-event-stream.service";
import { UtilService } from "src/app/core/service/util.service";
import { GeneratedType } from "../utils/generated-types";

type SubscriptionType = {
  opcode: GeneratedType<"Opcode">;
  objectType: GeneratedType<"ScreenEventType">;
};

const DEFAULT_PROCESS_TIMEOUT_IN_MS = 1000 * 60 * 5;

type ProgressTimeout = {
  durationInMs?: number;
  onTimeout: () => void;
};

type Options = {
  ids: string[];
  progressSubscription: SubscriptionType & {
    onNotification?: (id: string, event: GeneratedType<"ScreenEvent">) => void;
  };
  finalSubscription?: SubscriptionType & {
    screenEventResourceId: string;
    onNotification?: (event: GeneratedType<"ScreenEvent">) => void;
  };
  finally: () => void | Promise<void>;
};

@Injectable({
  providedIn: "root",
})
export class BatchProcessService {
  private readonly screenEventStreamService = inject(ScreenEventStreamService);
  private readonly utilService = inject(UtilService);

  private state = signal(new Map<string, boolean>());
  private values = computed(() => [...this.state().values()]);
  private progress = computed(() => {
    const v = this.values();
    return v.length
      ? Math.round((v.filter((done) => done).length / v.length) * 100)
      : 0;
  });
  private messages?: Subscription;
  private options?: Options;
  private timeout?: ReturnType<typeof setTimeout>;
  private progressTimeout?: ProgressTimeout;

  constructor() {
    effect(() => {
      if (this.progress() === 100 && !this.options?.finalSubscription) {
        Promise.resolve(this.options?.finally()).finally(() => this.stop());
      }
    });
  }

  subscribe(options: Options) {
    this.stop();
    this.options = options;
    this.state.set(new Map(options.ids.map((id) => [id, false])));
    const pending = new Set(options.ids);
    this.messages = this.screenEventStreamService.messages$.subscribe(
      (message) => {
        const id = message.objectId.resource;
        if (matches(options.progressSubscription, message) && pending.has(id)) {
          pending.delete(id);
          this.clearAndSetTimeout(this.progressTimeout);
          this.state.update((state) => new Map(state).set(id, true));
          options.progressSubscription.onNotification?.(id, message);
        }
        const finalSubscription = options.finalSubscription;
        if (
          finalSubscription &&
          matches(finalSubscription, message) &&
          id === finalSubscription.screenEventResourceId
        ) {
          try {
            finalSubscription.onNotification?.(message);
          } catch (error) {
            console.error("Batch final event callback failed", error);
          } finally {
            void Promise.resolve(options.finally()).finally(() => this.stop());
          }
        }
      },
    );
  }

  showProgress(message: string, progressTimeout?: ProgressTimeout) {
    this.utilService.openProgressDialog({
      progressPercentage: this.progress,
      message,
    });
    this.progressTimeout = progressTimeout;
    this.clearAndSetTimeout(this.progressTimeout);
  }

  stop() {
    clearTimeout(this.timeout);
    this.utilService.closeProgressDialog();
    this.clearSubscriptions();
  }

  update(ids: string[]) {
    this.state.update(
      (state) => new Map([...state, ...ids.map((id) => [id, true] as const)]),
    );
  }

  private clearSubscriptions() {
    this.messages?.unsubscribe();
    this.messages = undefined;
  }

  private clearAndSetTimeout(timeout?: ProgressTimeout) {
    clearTimeout(this.timeout);

    if (!timeout) return;

    this.timeout = setTimeout(() => {
      timeout.onTimeout();
      Promise.resolve(this.options?.finally()).finally(() => this.stop());
    }, timeout.durationInMs ?? DEFAULT_PROCESS_TIMEOUT_IN_MS);
  }
}

const matches = (
  subscription: SubscriptionType,
  message: GeneratedType<"ScreenEvent">,
) =>
  (subscription.objectType === "ANY" ||
    subscription.objectType === message.objectType) &&
  (subscription.opcode === "ANY" || subscription.opcode === message.opcode);
