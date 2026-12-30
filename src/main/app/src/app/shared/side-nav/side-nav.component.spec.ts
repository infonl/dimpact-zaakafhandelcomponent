/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { catchError, EMPTY, of, Subject } from "rxjs";
import { SessionStorageUtil } from "../storage/session-storage.util";
import { ButtonMenuItem } from "./menu-item/button-menu-item";
import { HrefMenuItem } from "./menu-item/href-menu-item";
import { LinkMenuItem } from "./menu-item/link-menu-item";
import { MenuItem, MenuItemType } from "./menu-item/menu-item";
import { AsyncButtonMenuItem } from "./menu-item/subscription-button-menu-item";
import { MenuMode, MenuState, SideNavComponent } from "./side-nav.component";
import { SideNavUtil } from "./side-nav.util";

describe(SideNavComponent.name, () => {
  const user = userEvent.setup();

  afterEach(() => {
    SessionStorageUtil.clearSessionStorage();
  });

  const renderSideNav = (menu: MenuItem[], activeItem: string | null = null) =>
    render(SideNavComponent, {
      inputs: { menu, activeItem },
      providers: [provideTranslateService()],
    });

  describe("menu item rendering", () => {
    it("should render header menu items", async () => {
      const headerItem: MenuItem = {
        type: MenuItemType.HEADER,
        title: "test.header",
        icon: "home",
      } as MenuItem;

      await renderSideNav([headerItem]);

      const subheaders = screen.getAllByRole("heading", { level: 3 });
      expect(subheaders.length).toBe(1);
      expect(subheaders[0]).toHaveTextContent("test.header");
    });

    it("should render divider after header menu items", async () => {
      const headerItem: MenuItem = {
        type: MenuItemType.HEADER,
        title: "test.header",
        icon: "home",
      } as MenuItem;

      await renderSideNav([headerItem]);

      expect(screen.getAllByRole("separator")).toHaveLength(1);
    });

    it("should render link menu items", async () => {
      const linkItem = new LinkMenuItem("test.link", "/test-url", "link");

      await renderSideNav([linkItem]);

      const anchor = screen.getByRole("link", { name: "test.link" });
      expect(anchor).toHaveAttribute("href", "/test-url");
    });

    it("should render button menu items", async () => {
      const buttonItem = new ButtonMenuItem(
        "test.button",
        () => {},
        "settings",
      );

      await renderSideNav([buttonItem]);

      expect(
        screen.getByRole("button", { name: "test.button" }),
      ).toBeInTheDocument();
    });

    it("shows the count of a button menu item in brackets behind its label", async () => {
      const buttonItem = new ButtonMenuItem(
        "notities",
        () => {},
        "sticky_note_2",
        undefined,
        2,
      );

      await renderSideNav([buttonItem]);

      expect(
        screen.getByRole("button", { name: "notities (2)" }),
      ).toBeInTheDocument();
    });

    it("shows only the label of a button menu item with a count of 0", async () => {
      const buttonItem = new ButtonMenuItem(
        "notities",
        () => {},
        "sticky_note_2",
        undefined,
        0,
      );

      await renderSideNav([buttonItem]);

      expect(
        screen.getByRole("button", { name: "notities" }),
      ).toBeInTheDocument();
    });

    it("shows the count in the tooltip of a button menu item when the menu is collapsed", async () => {
      const buttonItem = new ButtonMenuItem(
        "notities",
        () => {},
        "sticky_note_2",
        undefined,
        2,
      );

      SideNavUtil.store(MenuMode.CLOSED);
      await renderSideNav([buttonItem]);
      await waitFor(() =>
        expect(screen.getByText("sticky_note_2")).toHaveAccessibleDescription(
          "notities (2)",
        ),
      );
    });

    it("should render href menu items", async () => {
      const hrefItem = new HrefMenuItem(
        "test.href",
        "https://example.com",
        "open_in_new",
      );

      await renderSideNav([hrefItem]);

      const anchor = screen.getByRole("link", { name: "test.href" });
      expect(anchor).toHaveAttribute("href", "https://example.com");
    });

    it("should render href menu items as native anchor elements to enable browser navigation", async () => {
      const hrefItem = new HrefMenuItem(
        "test.href",
        "https://example.com",
        "open_in_new",
      );

      await renderSideNav([hrefItem]);

      expect(screen.getByRole("link", { name: "test.href" })).toHaveAttribute(
        "href",
        "https://example.com",
      );
    });

    it("should render href menu items with download URLs for document downloads", async () => {
      const downloadUrl = "/api/documents/12345/download";
      const hrefItem = new HrefMenuItem(
        "download.document",
        downloadUrl,
        "download",
      );

      await renderSideNav([hrefItem]);

      expect(
        screen.getByRole("link", { name: "download.document" }),
      ).toHaveAttribute("href", downloadUrl);
    });

    it("should render multiple menu items of different types", async () => {
      const menuItems: MenuItem[] = [
        {
          type: MenuItemType.HEADER,
          title: "test.header",
          icon: "home",
        } as MenuItem,
        new LinkMenuItem("test.link", "/test-url", "link"),
        new ButtonMenuItem("test.button", () => {}, "settings"),
        new HrefMenuItem("test.href", "https://example.com", "open_in_new"),
      ];

      await renderSideNav(menuItems);

      const navigation = within(screen.getByRole("navigation"));
      const [link, href, ...otherLinks] = navigation.getAllByRole("link");

      expect(navigation.getAllByRole("heading", { level: 3 })).toHaveLength(1);
      expect(link).toHaveAccessibleName("test.link");
      expect(href).toHaveAccessibleName("test.href");
      expect(otherLinks).toHaveLength(0);
      expect(navigation.getAllByRole("button")).toHaveLength(1);
      expect(
        navigation.getByRole("button", { name: "test.button" }),
      ).toBeInTheDocument();
    });
  });

  describe("menu item icons", () => {
    it("should display icon for link menu items", async () => {
      const linkItem = new LinkMenuItem("test.link", "/test-url", "dashboard");

      await renderSideNav([linkItem]);

      const menuItem = screen.getByRole("link", { name: "test.link" });
      expect(within(menuItem).getByText("dashboard")).toBeInTheDocument();
    });

    it("should display icon for button menu items", async () => {
      const buttonItem = new ButtonMenuItem(
        "test.button",
        () => {},
        "settings",
      );

      await renderSideNav([buttonItem]);

      const menuItem = screen.getByRole("button", { name: "test.button" });
      expect(within(menuItem).getByText("settings")).toBeInTheDocument();
    });

    it("should display icon for href menu items", async () => {
      const hrefItem = new HrefMenuItem(
        "test.href",
        "https://example.com",
        "open_in_new",
      );

      await renderSideNav([hrefItem]);

      const menuItem = screen.getByRole("link", { name: "test.href" });
      expect(within(menuItem).getByText("open_in_new")).toBeInTheDocument();
    });

    it("should display header icon when menu is closed", async () => {
      const headerItem: MenuItem = {
        type: MenuItemType.HEADER,
        title: "test.header",
        icon: "folder",
      } as MenuItem;

      SideNavUtil.store(MenuMode.CLOSED);
      await renderSideNav([headerItem]);

      const header = screen.getByRole("heading", { level: 3 });
      expect(within(header).getByText("folder")).toBeInTheDocument();
    });

    it("should use default icon for header when no icon provided", async () => {
      const headerItem: MenuItem = {
        type: MenuItemType.HEADER,
        title: "test.header",
      } as MenuItem;

      SideNavUtil.store(MenuMode.CLOSED);
      await renderSideNav([headerItem]);

      const header = screen.getByRole("heading", { level: 3 });
      expect(within(header).getByText("more_horiz")).toBeInTheDocument();
    });
  });

  describe("menu item states", () => {
    it("should disable link menu items when disabled property is true", async () => {
      const linkItem = new LinkMenuItem("test.link", "/test-url", "link");
      linkItem.disabled = true;

      await renderSideNav([linkItem]);

      const anchor = screen.getByRole("link", { name: "test.link" });
      expect(anchor).toHaveClass("mdc-list-item--disabled");
    });

    it("should disable button menu items when disabled property is true", async () => {
      const buttonItem = new ButtonMenuItem(
        "test.button",
        () => {},
        "settings",
      );
      buttonItem.disabled = true;

      await renderSideNav([buttonItem]);

      expect(
        screen.getByRole("button", { name: "test.button" }),
      ).toBeDisabled();
    });

    it("should disable href menu items when disabled property is true", async () => {
      const hrefItem = new HrefMenuItem(
        "test.href",
        "https://example.com",
        "open_in_new",
      );
      hrefItem.disabled = true;

      await renderSideNav([hrefItem]);

      const anchor = screen.getByRole("link", { name: "test.href" });
      expect(anchor).toHaveClass("mdc-list-item--disabled");
    });

    it("should activate link menu items when activated property is true", async () => {
      const linkItem = new LinkMenuItem("test.link", "/test-url", "link");
      linkItem.activated = true;

      await renderSideNav([linkItem]);

      const anchor = screen.getByRole("link", { name: "test.link" });
      expect(anchor).toHaveClass("mdc-list-item--activated");
    });

    it("should activate button menu items when matching activeItem", async () => {
      const buttonItem = new ButtonMenuItem(
        "test.button",
        () => {},
        "settings",
      );

      await renderSideNav([buttonItem], "test.button");

      const button = screen.getByRole("button", { name: "test.button" });
      expect(button).toHaveClass("mdc-list-item--activated");
    });
  });

  describe("menu item interactions", () => {
    it("should call button function when clicked", async () => {
      const mockFn = jest.fn();
      const buttonItem = new ButtonMenuItem("test.button", mockFn, "settings");

      await renderSideNav([buttonItem]);

      await user.click(screen.getByRole("button", { name: "test.button" }));

      expect(mockFn).toHaveBeenCalled();
    });

    it("keeps the button and runs the new action when the menu is rebuilt with an item of the same title, so a click during a reload is not lost", async () => {
      const staleAction = jest.fn();
      const freshAction = jest.fn();
      const { rerender } = await renderSideNav([
        new ButtonMenuItem("test.button", staleAction, "settings"),
      ]);
      const button = screen.getByRole("button", { name: "test.button" });

      await rerender({
        inputs: {
          menu: [new ButtonMenuItem("test.button", freshAction, "settings")],
        },
        partialUpdate: true,
      });

      expect(screen.getByRole("button", { name: "test.button" })).toBe(button);
      await user.click(button);
      expect(freshAction).toHaveBeenCalled();
      expect(staleAction).not.toHaveBeenCalled();
    });

    it("keeps the button of the remaining item when one of two items with the same title but a different id leaves the menu", async () => {
      const consoleWarn = jest.spyOn(console, "warn");
      const remainingAction = jest.fn();
      const { rerender } = await renderSideNav([
        new ButtonMenuItem("test.button", jest.fn(), "settings", "1"),
        new ButtonMenuItem("test.button", jest.fn(), "settings", "2"),
      ]);
      const secondButton = screen.getAllByRole("button", {
        name: "test.button",
      })[1];

      await rerender({
        inputs: {
          menu: [
            new ButtonMenuItem("test.button", remainingAction, "settings", "2"),
          ],
        },
        partialUpdate: true,
      });

      expect(screen.getByRole("button", { name: "test.button" })).toBe(
        secondButton,
      );
      await user.click(secondButton);
      expect(remainingAction).toHaveBeenCalled();
      expect(consoleWarn).not.toHaveBeenCalledWith(
        expect.stringContaining("NG0955"),
      );
    });

    it("should not call button function when disabled", async () => {
      const mockFn = jest.fn();
      const buttonItem = new ButtonMenuItem("test.button", mockFn, "settings");
      buttonItem.disabled = true;

      await renderSideNav([buttonItem]);

      await user.click(screen.getByRole("button", { name: "test.button" }));

      expect(mockFn).not.toHaveBeenCalled();
    });

    it("should emit activeItemChange when button is clicked", async () => {
      const buttonItem = new ButtonMenuItem(
        "test.button",
        () => {},
        "settings",
      );

      const activeItemChangeSpy = jest.fn();
      const { fixture } = await renderSideNav([buttonItem]);
      fixture.componentInstance.activeItem.subscribe(activeItemChangeSpy);

      await user.click(screen.getByRole("button", { name: "test.button" }));

      expect(activeItemChangeSpy).toHaveBeenCalledWith("test.button");
    });

    it("runs the action of an async button menu item", async () => {
      const action = jest.fn(() => of(void 0));
      const asyncButtonItem = new AsyncButtonMenuItem(
        "test.async",
        action,
        "cloud",
      );

      await renderSideNav([asyncButtonItem]);

      await user.click(screen.getByRole("button", { name: "test.async" }));

      expect(action).toHaveBeenCalled();
    });

    it("should re-enable button after async operation completes", async () => {
      const asyncButtonItem = new AsyncButtonMenuItem(
        "test.async",
        () => of(void 0),
        "cloud",
      );

      await renderSideNav([asyncButtonItem]);

      await user.click(screen.getByRole("button", { name: "test.async" }));

      await waitFor(() => {
        expect(asyncButtonItem.disabled).toBe(false);
      });
    });

    it.each([
      ["completes", (action: Subject<void>) => action.complete()],
      ["fails", (action: Subject<void>) => action.error(new Error("fake"))],
    ])(
      "shows the button enabled again once a slow async action %s",
      async (_, settle) => {
        const action = new Subject<void>();
        const asyncButtonItem = new AsyncButtonMenuItem(
          "test.async",
          () => action.pipe(catchError(() => EMPTY)),
          "cloud",
        );
        await renderSideNav([asyncButtonItem]);
        const button = screen.getByRole("button", { name: "test.async" });

        await user.click(button);
        await waitFor(() => expect(button).toBeDisabled());
        settle(action);

        await waitFor(() => expect(button).not.toBeDisabled());
      },
    );

    it("shows a button enabled again when code re-enables it later", async () => {
      const buttonItem = new ButtonMenuItem("test.button", jest.fn(), "home");
      buttonItem.disabled = true;
      await renderSideNav([buttonItem]);

      buttonItem.disabled = false;

      await waitFor(() =>
        expect(
          screen.getByRole("button", { name: "test.button" }),
        ).not.toBeDisabled(),
      );
    });
  });

  describe("menu toggle functionality", () => {
    it("should render toggle menu button in footer", async () => {
      await renderSideNav([]);

      expect(
        screen.getByRole("button", { name: "actie.menu.aanpassen" }),
      ).toBeInTheDocument();
    });

    it("should toggle menu mode from CLOSED to AUTO", async () => {
      const modeSpy = jest.fn();
      SideNavUtil.store(MenuMode.CLOSED);
      const { fixture } = await renderSideNav([]);
      fixture.componentInstance["mode"].subscribe(modeSpy);

      await user.click(
        screen.getByRole("button", { name: "actie.menu.aanpassen" }),
      );

      expect(fixture.componentInstance["menuMode"]()).toBe(MenuMode.AUTO);
      expect(modeSpy).toHaveBeenCalledWith("over");
    });

    it("should toggle menu mode from AUTO to OPEN", async () => {
      const modeSpy = jest.fn();
      SideNavUtil.store(MenuMode.AUTO);
      const { fixture } = await renderSideNav([]);
      fixture.componentInstance["mode"].subscribe(modeSpy);

      await user.click(
        screen.getByRole("button", { name: "actie.menu.aanpassen" }),
      );

      expect(fixture.componentInstance["menuMode"]()).toBe(MenuMode.OPEN);
      expect(modeSpy).toHaveBeenCalledWith("side");
    });

    it("should toggle menu mode from OPEN to CLOSED", async () => {
      const modeSpy = jest.fn();
      SideNavUtil.store(MenuMode.OPEN);
      const { fixture } = await renderSideNav([]);
      fixture.componentInstance["mode"].subscribe(modeSpy);

      await user.click(
        screen.getByRole("button", { name: "actie.menu.aanpassen" }),
      );

      expect(fixture.componentInstance["menuMode"]()).toBe(MenuMode.CLOSED);
      expect(modeSpy).toHaveBeenCalledWith("side");
    });
  });

  describe("menu hover behavior", () => {
    it("should open menu on mouse enter when in AUTO mode", async () => {
      SideNavUtil.store(MenuMode.AUTO);
      const { fixture } = await renderSideNav([]);

      await user.hover(screen.getByRole("navigation"));

      expect(fixture.componentInstance["menuState"]()).toBe(MenuState.OPEN);
    });

    it("should close menu on mouse leave when in AUTO mode", async () => {
      SideNavUtil.store(MenuMode.AUTO);
      const { fixture } = await renderSideNav([]);

      await user.hover(screen.getByRole("navigation"));
      await user.unhover(screen.getByRole("navigation"));

      expect(fixture.componentInstance["menuState"]()).toBe(MenuState.CLOSED);
    });

    it("should keep menu open on mouse leave when in OPEN mode", async () => {
      SideNavUtil.store(MenuMode.OPEN);
      const { fixture } = await renderSideNav([]);

      await user.hover(screen.getByRole("navigation"));
      await user.unhover(screen.getByRole("navigation"));

      expect(fixture.componentInstance["menuState"]()).toBe(MenuState.OPEN);
    });

    it("should keep menu closed on mouse enter when in CLOSED mode", async () => {
      SideNavUtil.store(MenuMode.CLOSED);
      const { fixture } = await renderSideNav([]);

      await user.hover(screen.getByRole("navigation"));

      expect(fixture.componentInstance["menuState"]()).toBe(MenuState.CLOSED);
    });
  });
});
