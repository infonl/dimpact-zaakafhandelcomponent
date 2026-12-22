/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

export type TableRequest = {
  pagination: Pagination;
  search?: Search;
  sort?: Sort;
};

export type Pagination = {
  pageNumber: number;
  pageSize: number;
};

export type Search = {
  predicateObject?: Record<string, unknown>;
};

export type Sort = {
  predicate?: string;
  direction?: string;
};
