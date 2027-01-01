/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  provideHttpClient,
  withInterceptorsFromDi,
  withXhr,
} from "@angular/common/http";
import { provideHttpClientTesting } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { MatSidenav } from "@angular/material/sidenav";
import { ActivatedRoute, RouterModule } from "@angular/router";
import { ExtendedComponentSchema } from "@formio/angular";
import { provideTranslateService } from "@ngx-translate/core";
import {
  provideQueryClient,
  QueryClient,
} from "@tanstack/angular-query-experimental";
import { of } from "rxjs";
import { testQueryClient } from "../../../../../setupJest";
import { ZaakafhandelParametersService } from "../../../admin/zaakafhandel-parameters.service";
import { UtilService } from "../../../core/service/util.service";
import { now, toApiDate, toApiDateTime, today } from "../../../date-time";
import { IdentityService } from "../../../identity/identity.service";
import { GeneratedType } from "../../../shared/utils/generated-types";
import {
  FormioSetupService,
  KNOWN_ZAC_FIELDS,
  ZAC_FIELD_ATTRIBUTE,
} from "./formio-setup-service";

export function runDataSource({ data }: ExtendedComponentSchema) {
  return (data as { custom: () => unknown }).custom();
}

export const groepComponent: ExtendedComponentSchema = {
  type: "select",
  key: "AM_TeamBehandelaar_Groep",
  input: true,
  attributes: {
    [ZAC_FIELD_ATTRIBUTE]: KNOWN_ZAC_FIELDS.GROEP,
  },
};

export const medewerkerComponent: ExtendedComponentSchema = {
  type: "select",
  key: "AM_TeamBehandelaar_Medewerker",
  input: true,
  attributes: {
    [ZAC_FIELD_ATTRIBUTE]: KNOWN_ZAC_FIELDS.MEDEWERKER,
  },
};

export const smartDocumentsTemplateGroupsComponent = {
  type: "select",
  key: "Fake_Smart_Documents_Template_Groups",
  input: true,
  attributes: {
    [ZAC_FIELD_ATTRIBUTE]: KNOWN_ZAC_FIELDS.SMART_DOCUMENTS_TEMPLATE_GROUPS,
  },
} satisfies ExtendedComponentSchema;

export const smartDocumentsTemplateGroupTemplatesComponent = {
  type: "select",
  key: "SD_SmartDocuments_TemplateGroupTemplates",
  input: true,
  refreshOn: smartDocumentsTemplateGroupsComponent.key,
  attributes: {
    [ZAC_FIELD_ATTRIBUTE]:
      KNOWN_ZAC_FIELDS.SMART_DOCUMENTS_TEMPLATE_GROUP_TEMPLATES,
  },
} satisfies ExtendedComponentSchema;

export const documentsFieldset: ExtendedComponentSchema = {
  type: "select",
  key: "ZAAK_Documents_Select",
  input: true,
  multiple: true,
  attributes: {
    [ZAC_FIELD_ATTRIBUTE]: KNOWN_ZAC_FIELDS.DOCUMENTEN,
  },
};

export const unsignedDocumentsFieldset: ExtendedComponentSchema = {
  type: "datagrid",
  key: "ZAAK_Documenten_Ondertekenen_Selectie",
  input: true,
  attributes: {
    [ZAC_FIELD_ATTRIBUTE]: KNOWN_ZAC_FIELDS.DOCUMENTEN_NIET_ONDERTEKEND,
  },
};

export const selectedUnsignedDocumentsFieldset: ExtendedComponentSchema = {
  type: "datagrid",
  key: "ZAAK_Documenten_Te_Ondertekenen",
  input: true,
  refreshOn: "ZAAK_Documenten_Ondertekenen_Selectie",
  attributes: {
    [ZAC_FIELD_ATTRIBUTE]: KNOWN_ZAC_FIELDS.GEKOZEN_DOCUMENTEN_NIET_ONDERTEKEND,
  },
};

export const regelLinkColumn: ExtendedComponentSchema = {
  type: "htmlelement",
  key: "openen",
  input: false,
  tableView: false,
  attributes: {
    [ZAC_FIELD_ATTRIBUTE]: KNOWN_ZAC_FIELDS.REGEL_LINK,
  },
};

export const regelLinkViewIconColumn: ExtendedComponentSchema = {
  type: "htmlelement",
  key: "openen",
  input: false,
  tableView: false,
  attributes: {
    [ZAC_FIELD_ATTRIBUTE]: KNOWN_ZAC_FIELDS.REGEL_LINK_VIEW_ICON,
  },
};

export const referenceTableFieldset: ExtendedComponentSchema = {
  type: "select",
  key: "RT_ReferenceTable_Values",
  input: true,
  properties: {
    ReferenceTable_Code: "COMMUNICATIEKANAAL",
  },
  attributes: {
    [ZAC_FIELD_ATTRIBUTE]: KNOWN_ZAC_FIELDS.REFERENTIE_TABEL,
  },
};

export const document1 = { uuid: "doc-1", titel: "Document One" };
export const document2 = { uuid: "doc-2", titel: "Document Two" };
export const signedDocument = {
  uuid: "doc-3",
  titel: "Document Three",
  ondertekening: { soort: "Digitaal", datum: "2026-01-01" },
};

export const taak: GeneratedType<"RestTask"> = {
  id: "test-id",
  zaakUuid: "test-zaakUuid",
  zaaktypeUUID: "test-zaaktype-uuid",
  behandelaar: undefined,
  groep: undefined,
  naam: "test-taak",
  fataledatum: toApiDate(today()),
  creatiedatumTijd: toApiDateTime(now()),
  formioFormulier: {},
  rechten: {
    canLezen: true,
    canToekennen: true,
    canWijzigen: true,
    canToevoegenDocument: true,
  },
  status: "TOEGEKEND",
  taakdata: {},
  formulierDefinitieId: "test-formulierDefinitieId",
  tabellen: {},
  taakdocumenten: [],
  taakinformatie: {},
  toelichting: undefined,
  toekenningsdatumTijd: toApiDateTime(now()),
  zaaktypeOmschrijving: "test-zaaktypeOmschrijving",
  zaakIdentificatie: "test-zaakIdentificatie",
};

export function configureFormioSetupServiceTestBed() {
  TestBed.configureTestingModule({
    imports: [MatSidenav, RouterModule.forRoot([])],
    providers: [
      UtilService,
      IdentityService,
      ZaakafhandelParametersService,
      FormioSetupService,
      QueryClient,
      {
        provide: ActivatedRoute,
        useValue: { data: of({ taak }) },
      },
      provideHttpClient(withXhr(), withInterceptorsFromDi()),
      provideHttpClientTesting(),
      provideQueryClient(testQueryClient),
      provideTranslateService(),
    ],
  });

  return {
    formioSetupService: TestBed.inject(FormioSetupService),
    utilService: TestBed.inject(UtilService),
  };
}
