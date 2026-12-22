/*
 * SPDX-FileCopyrightText: 2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

export const FileFormat = {
  PDF: "application/pdf",
  JPEG: "image/jpeg",
  BMP: "image/bmp",
  GIF: "image/gif",
  PNG: "image/png",
  TEXT: "text/plain",
  XLSX: "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
  XLS: "application/vnd.ms-excel",
  EML: "message/rfc822",
  PPTX: "application/vnd.openxmlformats-officedocument.presentationml.presentation",
  PPT: "application/vnd.ms-powerpoint",
  DOCX: "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
  DOC: "application/msword",
  ODT: "application/vnd.oasis.opendocument.text",
  VSD: "application/vnd.visio",
  RTF: "application/rtf",
} as const;
export type FileFormat = (typeof FileFormat)[keyof typeof FileFormat];

export const FileFormatExtensionMapping = {
  [FileFormat["PDF"]]: ".pdf",
  [FileFormat["JPEG"]]: ".jpg/.jpeg",
  [FileFormat["BMP"]]: ".bmp",
  [FileFormat["GIF"]]: ".gif",
  [FileFormat["PNG"]]: ".png",
  [FileFormat["TEXT"]]: ".txt",
  [FileFormat["XLSX"]]: ".xlsx",
  [FileFormat["XLS"]]: ".xls",
  [FileFormat["EML"]]: ".eml",
  [FileFormat["PPTX"]]: ".pptx",
  [FileFormat["PPT"]]: ".ppt",
  [FileFormat["DOCX"]]: ".docx",
  [FileFormat["DOC"]]: ".doc",
  [FileFormat["ODT"]]: ".odt",
  [FileFormat["VSD"]]: ".vsd",
  [FileFormat["RTF"]]: ".rtf",
};

export class FileFormatUtil {
  static isPreviewAvailable(format?: string | null): boolean {
    return (
      format === FileFormat.PDF ||
      format === FileFormat.JPEG ||
      format === FileFormat.PNG ||
      format === FileFormat.GIF
    );
  }

  static isImage(format?: string | null): boolean {
    return (
      format === FileFormat.JPEG ||
      format === FileFormat.PNG ||
      format === FileFormat.GIF ||
      format === FileFormat.BMP
    );
  }

  static isOffice(format?: string | null): boolean {
    return (
      format === FileFormat.DOC ||
      format === FileFormat.DOCX ||
      format === FileFormat.PPTX ||
      format === FileFormat.PPT ||
      format === FileFormat.XLS ||
      format === FileFormat.XLSX
    );
  }
}
