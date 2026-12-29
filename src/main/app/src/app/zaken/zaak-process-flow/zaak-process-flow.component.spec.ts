/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { MatDrawer } from "@angular/material/sidenav";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial } from "src/test-helpers";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZaakProcessFlowComponent } from "./zaak-process-flow.component";

const ZAAK = fromPartial<GeneratedType<"RestZaak">>({
  uuid: "test-uuid",
  identificatie: "ZAAK-2026-001",
  bpmnProcessDefinition: {
    processDefinitionKey: "test-key",
    processDefinitionName: "Test Process",
    processDefinitionVersion: 3,
  },
});

describe(ZaakProcessFlowComponent.name, () => {
  const renderProcessFlow = async () => {
    const close = jest.fn();
    await render(ZaakProcessFlowComponent, {
      inputs: { sideNav: fromPartial<MatDrawer>({ close }), zaak: ZAAK },
      providers: [provideTranslateService()],
    });
    return { close, user: userEvent.setup() };
  };

  const findButton = (tooltip: string) =>
    screen.findByRole("button", { description: tooltip });

  const getImage = (): HTMLImageElement =>
    screen.getByRole("img", { name: "Test Process - versie 3" });

  const getZoomTransform = (): string => getImage().style.transform;

  const mockScrollBy = () => {
    const scrollByMock = jest.fn();
    Object.defineProperty(HTMLElement.prototype, "scrollBy", {
      value: scrollByMock,
      configurable: true,
    });
    return scrollByMock;
  };

  afterEach(() => {
    delete (HTMLElement.prototype as Partial<HTMLElement>).scrollBy;
  });

  describe("header", () => {
    it("shows the zaak identificatie", async () => {
      await renderProcessFlow();
      expect(
        screen.getByRole("heading", { level: 3, name: /ZAAK-2026-001/ }),
      ).toBeInTheDocument();
    });

    it("calls sideNav.close() when the close button is clicked", async () => {
      const { close, user } = await renderProcessFlow();
      await user.click(screen.getByText("close"));
      expect(close).toHaveBeenCalled();
    });
  });

  describe("zoom-in button", () => {
    it("increases the zoom level when clicked", async () => {
      const { user } = await renderProcessFlow();
      expect(getZoomTransform()).toBe("scale(1)");
      await user.click(await findButton("actie.zoom.in"));
      expect(getZoomTransform()).toBe("scale(1.25)");
    });

    it("is disabled at maximum zoom", async () => {
      const { user } = await renderProcessFlow();
      for (let i = 0; i < 12; i++) {
        await user.click(await findButton("actie.zoom.in"));
      }
      expect(await findButton("actie.zoom.in")).toBeDisabled();
    });
  });

  describe("zoom-out button", () => {
    it("decreases the zoom level when clicked", async () => {
      const { user } = await renderProcessFlow();
      await user.click(await findButton("actie.zoom.in"));
      await user.click(await findButton("actie.zoom.out"));
      expect(getZoomTransform()).toBe("scale(1)");
    });

    it("is disabled at minimum zoom", async () => {
      const { user } = await renderProcessFlow();
      for (let i = 0; i < 3; i++) {
        await user.click(await findButton("actie.zoom.out"));
      }
      expect(await findButton("actie.zoom.out")).toBeDisabled();
    });
  });

  describe("reset zoom button", () => {
    it("resets zoom to 1 after zooming in", async () => {
      const { user } = await renderProcessFlow();
      await user.click(await findButton("actie.zoom.in"));
      expect(getZoomTransform()).toBe("scale(1.25)");

      await user.click(await findButton("actie.zoom.reset"));
      expect(getZoomTransform()).toBe("scale(1)");
    });
  });

  describe("diagram image", () => {
    it("shows the process diagram for the given zaak", async () => {
      await renderProcessFlow();
      expect(getImage().src).toContain("/rest/zaken/test-uuid/process-diagram");
    });

    it("includes a cache-busting timestamp in the src", async () => {
      await renderProcessFlow();
      expect(getImage().src).toContain("?t=");
    });

    it("applies the scale transform reflecting the current zoom level", async () => {
      await renderProcessFlow();
      expect(getZoomTransform()).toBe("scale(1)");
    });

    it("zooms in when the diagram is clicked", async () => {
      const { user } = await renderProcessFlow();
      await user.click(getImage());
      expect(getZoomTransform()).toBe("scale(1.25)");
    });
  });

  describe("keyboard shortcuts", () => {
    it("zooms in on ArrowUp", async () => {
      const { user } = await renderProcessFlow();
      await user.keyboard("{ArrowUp}");
      expect(getZoomTransform()).toBe("scale(1.25)");
    });

    it("zooms out on ArrowDown", async () => {
      const { user } = await renderProcessFlow();
      await user.keyboard("{ArrowUp}");
      await user.keyboard("{ArrowDown}");
      expect(getZoomTransform()).toBe("scale(1)");
    });

    it("scrolls the diagram container left on ArrowLeft", async () => {
      const { user } = await renderProcessFlow();
      const scrollByMock = mockScrollBy();

      await user.keyboard("{ArrowLeft}");

      expect(scrollByMock).toHaveBeenCalledWith({
        left: -100,
        behavior: "smooth",
      });
      expect(scrollByMock.mock.contexts[0]).toHaveClass("diagram-container");
    });

    it("scrolls the diagram container right on ArrowRight", async () => {
      const { user } = await renderProcessFlow();
      const scrollByMock = mockScrollBy();

      await user.keyboard("{ArrowRight}");

      expect(scrollByMock).toHaveBeenCalledWith({
        left: 100,
        behavior: "smooth",
      });
      expect(scrollByMock.mock.contexts[0]).toHaveClass("diagram-container");
    });

    it("does not zoom when an input element has focus", async () => {
      const { user } = await renderProcessFlow();
      const input = document.createElement("input");
      document.body.appendChild(input);
      input.focus();

      await user.keyboard("{ArrowUp}");

      expect(getZoomTransform()).toBe("scale(1)");
      document.body.removeChild(input);
    });
  });
});
