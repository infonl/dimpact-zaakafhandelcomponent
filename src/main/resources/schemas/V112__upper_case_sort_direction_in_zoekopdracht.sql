/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

-- The REST API writes a sort direction as ASC or DESC, and no sort direction as null. A saved search holds the list
-- parameters of the frontend as JSON text, so its sort direction ("asc", "desc" or "") is changed too. The werklijsten
-- of zaken and taken keep it in sorteerRichting, the lists of documents and productaanvragen in order.
DO $$
DECLARE
    saved_search RECORD;
    changed_count BIGINT := 0;
BEGIN
    FOR saved_search IN
        SELECT id_zoekopdracht, json_zoekopdracht
        FROM ${schema}.zoekopdracht
        WHERE json_zoekopdracht LIKE '%"sorteerRichting"%' OR json_zoekopdracht LIKE '%"order"%'
    LOOP
        BEGIN
            UPDATE ${schema}.zoekopdracht
            SET json_zoekopdracht = (
                saved_search.json_zoekopdracht::JSONB || (
                    SELECT COALESCE(
                        jsonb_object_agg(
                            field_name,
                            CASE field_value
                                WHEN '"asc"'::JSONB THEN '"ASC"'::JSONB
                                WHEN '"desc"'::JSONB THEN '"DESC"'::JSONB
                                WHEN '""'::JSONB THEN 'null'::JSONB
                                ELSE field_value
                            END
                        ),
                        '{}'::JSONB
                    )
                    FROM jsonb_each(saved_search.json_zoekopdracht::JSONB) AS field(field_name, field_value)
                    WHERE field_name IN ('sorteerRichting', 'order')
                )
            )::TEXT
            WHERE id_zoekopdracht = saved_search.id_zoekopdracht;
            changed_count := changed_count + 1;
        EXCEPTION
            WHEN invalid_text_representation OR invalid_parameter_value THEN
                RAISE WARNING 'V112: zoekopdracht % does not hold a valid JSON object, left it unchanged',
                    saved_search.id_zoekopdracht;
        END;
    END LOOP;
    RAISE NOTICE 'V112: changed the sort direction in % zoekopdracht(en)', changed_count;
END;
$$;
