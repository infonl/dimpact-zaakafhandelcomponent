// SPDX-FileCopyrightText: 2026 INFO.nl
// SPDX-License-Identifier: EUPL-1.2+

import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";

jest.mock("ol/coordinate.js", () => ({}));
jest.mock("ol/extent.js", () => ({
  getWidth: jest.fn(() => 0),
  getTopLeft: jest.fn(() => [0, 0]),
}));
jest.mock("ol/geom.js", () => ({
  Point: jest.fn((coordinates: unknown) => ({ coordinates })),
  Polygon: jest.fn((coordinates: unknown) => ({ coordinates })),
}));
jest.mock("ol/index.js", () => ({
  Map: jest.fn(() => {
    const view = { fit: jest.fn() };
    return {
      setTarget: jest.fn(),
      getView: jest.fn(() => view),
      getSize: jest.fn(() => [400, 300]),
    };
  }),
  View: jest.fn(),
  Feature: jest.fn((properties: { geometry: unknown }) => ({
    setStyle: jest.fn(),
    getGeometry: () => properties.geometry,
  })),
}));
jest.mock("ol/interaction", () => ({
  defaults: jest.fn(() => []),
}));
jest.mock("ol/layer.js", () => ({
  Tile: jest.fn(),
  Vector: jest.fn(),
}));
jest.mock("ol/proj.js", () => ({
  get: jest.fn(() => ({
    getExtent: jest.fn(() => [0, 0, 100, 100]),
    setExtent: jest.fn(),
  })),
}));
jest.mock("ol/proj/proj4.js", () => ({ register: jest.fn() }));
jest.mock("ol/source.js", () => ({
  WMTS: jest.fn(),
  Vector: jest.fn(() => {
    let features: unknown[] = [];
    return {
      addFeature: jest.fn((feature: unknown) => features.push(feature)),
      clear: jest.fn(() => (features = [])),
      getFeatures: jest.fn(() => features),
      getExtent: jest.fn(() => [10, 20, 30, 40]),
    };
  }),
}));
jest.mock("ol/style.js", () => ({
  Style: jest.fn(),
  Fill: jest.fn(),
  Stroke: jest.fn(),
  Text: jest.fn(),
}));
jest.mock("ol/tilegrid/WMTS.js", () => jest.fn());
jest.mock("proj4", () => ({
  default: Object.assign(jest.fn(), { defs: jest.fn() }),
  defs: jest.fn(),
}));

import * as ol from "ol/index.js";
import * as source from "ol/source.js";
import { fromPartial, required } from "src/test-helpers";
import { GeneratedType } from "../../shared/utils/generated-types";
import { BagLocatieComponent } from "./bag-locatie.component";

type Geometry = GeneratedType<"RestGeometry">;

const point = (longitude: number, latitude: number) =>
  fromPartial<Geometry>({ type: "POINT", point: { longitude, latitude } });

const polygon = (...coordinates: [number, number][]) =>
  fromPartial<Geometry>({
    type: "POLYGON",
    polygon: [
      coordinates.map(([longitude, latitude]) => ({ longitude, latitude })),
    ] as unknown as Geometry["polygon"],
  });

describe(BagLocatieComponent.name, () => {
  const map = () =>
    required(jest.mocked(ol.Map).mock.results.at(-1), "created map")
      .value as ol.Map;
  const geometrieSource = () =>
    required(
      jest.mocked(source.Vector).mock.results.at(-1),
      "created vector source",
    ).value as {
      getFeatures: () => { getGeometry: () => { coordinates: unknown } }[];
    };
  const drawnCoordinates = () =>
    geometrieSource()
      .getFeatures()
      .map((feature) => feature.getGeometry().coordinates);

  const renderLocatie = async (bagGeometrie?: Geometry) => {
    const { rerender } = await render(BagLocatieComponent, {
      inputs: { bagGeometrie },
      providers: [provideTranslateService()],
    });
    const changeGeometrie = (changedGeometrie?: Geometry) =>
      rerender({
        inputs: { bagGeometrie: changedGeometrie },
        partialUpdate: true,
      });
    return { changeGeometrie };
  };

  it("attaches the map to its container once the view has been rendered", async () => {
    await renderLocatie(point(5.1, 52.1));

    await waitFor(() =>
      expect(map().setTarget).toHaveBeenCalledWith(
        screen.getByRole("region", { name: "kaart" }),
      ),
    );
  });

  it("draws nothing and does not zoom without a geometry", async () => {
    await renderLocatie();

    expect(drawnCoordinates()).toEqual([]);
    expect(map().getView().fit).not.toHaveBeenCalled();
  });

  it("draws a point geometry once and zooms the map to it", async () => {
    await renderLocatie(point(5.1, 52.1));

    expect(drawnCoordinates()).toEqual([[5.1, 52.1]]);
    expect(map().getView().fit).toHaveBeenCalledWith(
      [10, 20, 30, 40],
      expect.objectContaining({ maxZoom: 14 }),
    );
  });

  it("draws a polygon geometry", async () => {
    await renderLocatie(polygon([4.9, 52.3], [4.91, 52.3], [4.9, 52.31]));

    expect(drawnCoordinates()).toEqual([
      expect.arrayContaining([
        [
          [4.9, 52.3],
          [4.91, 52.3],
          [4.9, 52.31],
        ],
      ]),
    ]);
  });

  it("draws every geometry of a geometry collection", async () => {
    await renderLocatie(
      fromPartial<Geometry>({
        type: "GEOMETRY_COLLECTION",
        geometrycollection: [
          point(5.1, 52.1),
          polygon([4.9, 52.3], [4.91, 52.3], [4.9, 52.31]),
        ],
      }),
    );

    expect(drawnCoordinates()).toEqual([
      [5.1, 52.1],
      expect.arrayContaining([
        [
          [4.9, 52.3],
          [4.91, 52.3],
          [4.9, 52.31],
        ],
      ]),
    ]);
    expect(map().getView().fit).toHaveBeenCalledTimes(1);
  });

  it("replaces the drawn geometry and zooms again when the geometry changes", async () => {
    const { changeGeometrie } = await renderLocatie(point(5.1, 52.1));

    await changeGeometrie(point(4.9, 52.3));

    await waitFor(() => expect(drawnCoordinates()).toEqual([[4.9, 52.3]]));
    expect(map().getView().fit).toHaveBeenCalledTimes(2);
  });

  it("keeps the drawn geometry when the geometry is removed", async () => {
    const { changeGeometrie } = await renderLocatie(point(5.1, 52.1));

    await changeGeometrie(undefined);

    await waitFor(() => expect(drawnCoordinates()).toEqual([[5.1, 52.1]]));
    expect(map().getView().fit).toHaveBeenCalledTimes(1);
  });
});
