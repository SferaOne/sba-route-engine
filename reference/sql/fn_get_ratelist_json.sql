-- DROP FUNCTION fruityloops.fn_get_ratelist_json(date, int4, varchar, int4, int4, int4, varchar);

CREATE OR REPLACE FUNCTION fruityloops.fn_get_ratelist_json(v_on_date date, v_place_to_id integer, v_place_from_id character varying, v_unit_type integer, v_client_id integer DEFAULT '-99'::integer, v_lang integer DEFAULT 0, v_token character varying DEFAULT ''::character varying)
 RETURNS json
 LANGUAGE plpgsql
AS $function$
DECLARE
	p_result json;
    p_on_date date;
    p_rmb_rate NUMERIC;
    p_usd_rate NUMERIC;
BEGIN
	INSERT INTO backup.log(message) VALUES('fruityloops.fn_get_ratelist_json.v_client_id = '||v_client_id::VARCHAR);

    v_client_id = CASE WHEN COALESCE(v_client_id, 0) = 0 THEN -99 ELSE COALESCE(v_client_id, -99) END;

    EXECUTE fruityloops.fn_add_search_param_history(
		v_client_id, 1, v_place_from_id, v_place_to_id::VARCHAR, v_unit_type::VARCHAR, v_on_date,
		v_lang, '', '', v_token);

	SELECT DISTINCT
		max(r.date_to)
    INTO p_on_date
		FROM logistic.prc_rate_tree r
		WHERE r.base_place_to_id = v_place_to_id
        	AND r.unit_type = v_unit_type
            AND r.base_place_from_id = ANY(string_to_array(v_place_from_id, ',')::integer[]);

	IF p_on_date < v_on_date THEN
    	v_on_date = p_on_date - interval '1 day';
    END IF;

--    v_on_date = p_on_date - interval '1 day';

	INSERT INTO backup.log(message) VALUES('2 - fruityloops.fn_get_ratelist_json.v_client_id = '||v_client_id::VARCHAR);

	IF COALESCE(v_lang, 0) = 0 THEN
    	p_result = fruityloops.fn_get_ratelist_rus_json(v_on_date, v_place_to_id, v_place_from_id, v_unit_type, v_client_id);
    ELSE
    	p_result = fruityloops.fn_get_ratelist_eng_json(v_on_date, v_place_to_id, v_place_from_id, v_unit_type, v_client_id);
    END IF;

	RETURN COALESCE(p_result, '[]');
END;
$function$
;
