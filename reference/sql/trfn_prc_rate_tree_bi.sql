CREATE OR REPLACE FUNCTION "public"."trfn_prc_rate_tree_bi" ()  RETURNS trigger
  VOLATILE
AS $body$
DECLARE
    p_start_record logistic.prc_static_rate%rowtype;
    p_place_name_from varchar;
    p_place_name_to varchar;
    p_ext_place_name_from varchar;
    p_ext_place_name_to varchar;
    p_transporter varchar;
    p_charterer varchar;
BEGIN
	SELECT * INTO p_start_record FROM logistic.prc_static_rate WHERE id = NEW.sid;
	SELECT r1.name INTO p_place_name_from FROM logistic.ref_places r1 WHERE r1.id = p_start_record.place_from;
    SELECT r4.name INTO p_place_name_to FROM logistic.ref_places r4 WHERE r4.id = p_start_record.place_to;
    
   	SELECT r2.name INTO p_ext_place_name_from FROM logistic.ref_point r2 WHERE r2.id = p_start_record.place_from_ext_id;
    SELECT r5.name INTO p_ext_place_name_to FROM logistic.ref_point r5 WHERE r5.id = p_start_record.place_to_ext_id;
    
   	SELECT r3.shortname INTO p_transporter FROM fin.ref_contragent r3 WHERE r3.id = p_start_record.transporter_id;
    SELECT r6.shortname INTO p_charterer FROM fin.ref_contragent r6 WHERE r6.id = p_start_record.charterer_id;
    
    NEW.is_auto := COALESCE(NEW.is_auto, 0);
    
    IF COALESCE(NEW.pid, 0) = 0 THEN
	    NEW.ids := ARRAY[NEW.sid];
--        NEW.key := md5(array_to_string(ARRAY[NEW.sid], ','));
        NEW.key := COALESCE(NEW.key, md5(array_to_string(ARRAY[NEW.sid], ',')));
        NEW.place_from := p_start_record.place_from;
        NEW.place_to := p_start_record.place_to;
        NEW.places := ARRAY[p_start_record.place_from, p_start_record.place_to];
        IF p_start_record.delivery_type = 519 THEN
        	NEW.path2 := ARRAY[p_place_name_from, p_ext_place_name_from, p_place_name_to||COALESCE(' ('||p_ext_place_name_to||')', '')];
        ELSE
	        NEW.path2 := ARRAY[p_place_name_from||COALESCE(' ('||p_ext_place_name_from||')', ''), p_place_name_to||COALESCE(' ('||p_ext_place_name_to||')', '')];
        END IF;
        NEW.path := ARRAY[p_place_name_from, p_place_name_to];
        NEW.charterer_path := ARRAY[p_charterer];
        NEW.transporter_path := ARRAY[p_transporter];
        NEW.services := ARRAY[p_start_record.delivery_type];
        
        NEW.charterer_id := p_start_record.charterer_id;
        NEW.transporter_id := p_start_record.transporter_id;
        NEW.base_place_from_id := p_start_record.place_from;
        NEW.base_place_to_id := p_start_record.place_to;
        NEW.client_id := p_start_record.client_id;
        NEW.is_nak := CASE WHEN (COALESCE(p_start_record.client_id, 0) != 0) THEN 1 ELSE 0 END;
        NEW.is_in_rate := 1;
    END IF;

	RETURN NEW;
END;
$body$ LANGUAGE plpgsql