CREATE OR REPLACE FUNCTION "public"."fillfn_prc_rate_tree_tr" ()  RETURNS trigger
  VOLATILE
AS $body$
DECLARE
    p_start_record logistic.prc_static_rate%rowtype;
    p_full_nak_idiotes INTEGER[];
BEGIN
	p_full_nak_idiotes = string_to_array(gorgona.ad_get_setting_value('charterer_ids_full_nak'), ',')::INTEGER[];
	SELECT * INTO p_start_record FROM logistic.prc_static_rate WHERE id = NEW.sid;
    
    IF TG_TABLE_NAME = '__tmp_prc_rate_tree' THEN 
		INSERT INTO __tmp_prc_rate_tree(sid, pid, date_from, date_to, valid
    		, place_from, place_to, ids, places, path2, path, charterer_path, transporter_path
        	, services, key, unit_type, is_drop_control, is_alarm, is_hot, is_inside, is_agent
            , is_nak, client_id, is_in_rate)
			SELECT 
    	    	z.id
	            , NEW.sid
	            , CASE 
		    		WHEN z.date_from = p_start_record.date_from THEN z.date_from
			        WHEN z.date_from != p_start_record.date_from AND z.date_from > p_start_record.date_from THEN z.date_from
	    		    WHEN z.date_from != p_start_record.date_from AND z.date_from < p_start_record.date_from THEN p_start_record.date_from
			    END
	    		, CASE
		    		WHEN z.date_to = p_start_record.date_to THEN z.date_to
			    	WHEN z.date_to != p_start_record.date_to AND z.date_to < p_start_record.date_to THEN z.date_to
		    		WHEN z.date_to != p_start_record.date_to AND z.date_to > p_start_record.date_to THEN p_start_record.date_to
			    END
	    		, (CASE 
	    			WHEN z.date_from = p_start_record.date_from THEN z.date_from
		        	WHEN z.date_from != p_start_record.date_from AND z.date_from > p_start_record.date_from THEN z.date_from
			        WHEN z.date_from != p_start_record.date_from AND z.date_from < p_start_record.date_from THEN p_start_record.date_from
			    END < CASE
	    			WHEN z.date_to = p_start_record.date_to THEN z.date_to
		    		WHEN z.date_to != p_start_record.date_to AND z.date_to < p_start_record.date_to THEN z.date_to
			    	WHEN z.date_to != p_start_record.date_to AND z.date_to > p_start_record.date_to THEN p_start_record.date_to
			    END)
	            , z.place_from
	            , z.place_to
	--            , NEW.ids||ARRAY[NEW.sid, z.id]
	--            , NEW.places||ARRAY[z.place_from, z.place_to]
	            , NEW.ids||ARRAY[z.id]
	            , NEW.places||ARRAY[z.place_to]
	            , NEW.path2||ARRAY[(r4.name||COALESCE(' ('||r5.name||')', ''))::varchar]
	            , NEW.path||ARRAY[(r4.name)::varchar]
	            , NEW.charterer_path||ARRAY[r3.shortname]
	            , NEW.transporter_path||ARRAY[r6.shortname]
	            , NEW.services||ARRAY[z.delivery_type]
	            , md5(array_to_string(NEW.ids||ARRAY[z.id], ','))
	            , z.unit_type
	            , FALSE
	            , NEW.is_alarm
                , NEW.is_hot
                , NEW.is_inside
                , NEW.is_agent
                , NEW.is_nak
                , NEW.client_id
                , NEW.is_in_rate
	        FROM ( 
            	SELECT *
                FROM logistic.prc_static_rate b
                WHERE b.place_from = p_start_record.place_to
	        		AND b.unit_type = NEW.unit_type
                    AND COALESCE(b.is_alarm, 0) = COALESCE(NEW.is_alarm, 0)
	            	AND COALESCE(p_start_record.place_to_ext_id, 0) = COALESCE(b.place_from_ext_id, 0)
                    AND b.date_to > p_start_record.date_from
                    AND b.date_to > now()::date) z
	        	JOIN logistic.ref_places r4 ON r4.id = z.place_to
	            JOIN fin.ref_contragent r3 ON r3.id = z.charterer_id
	            JOIN fin.ref_contragent r6 ON r6.id = z.transporter_id
	            JOIN logistic.ref_point r5 ON r5.id = z.place_to_ext_id
	    	WHERE 1 = 1
--	        	AND z.place_from = p_start_record.place_to
--	        	AND z.unit_type = NEW.unit_type
	    		AND (CASE 
			    	WHEN z.date_from = p_start_record.date_from THEN z.date_from
	        		WHEN z.date_from != p_start_record.date_from AND z.date_from > p_start_record.date_from THEN z.date_from
			        WHEN z.date_from != p_start_record.date_from AND z.date_from < p_start_record.date_from THEN p_start_record.date_from
			    END < CASE
			    	WHEN z.date_to = p_start_record.date_to THEN z.date_to
			    	WHEN z.date_to != p_start_record.date_to AND z.date_to < p_start_record.date_to THEN z.date_to
			    	WHEN z.date_to != p_start_record.date_to AND z.date_to > p_start_record.date_to THEN p_start_record.date_to
			    END) IS TRUE
	    		AND z.delivery_type != 259
				AND (CASE 
					WHEN z.delivery_type = 214 AND p_start_record.place_to = 58 THEN 1
	                WHEN z.delivery_type = 214 AND p_start_record.place_to != 58 THEN 
                    	CASE 
                        	WHEN p_start_record.is_agent = 1 AND p_start_record.condition_id = 99 THEN 8332 
                        ELSE p_start_record.charterer_id END -- p_start_record.charterer_id 
	                WHEN z.delivery_type != 213 THEN 
                    	CASE 
                        	WHEN p_start_record.is_agent = 1 AND p_start_record.condition_id = 99 THEN 8332 
                        ELSE p_start_record.charterer_id END -- p_start_record.charterer_id 
	            ELSE 1 END = CASE 
	            	WHEN z.delivery_type = 214 AND p_start_record.place_to = 58 THEN 1
	                WHEN z.delivery_type = 214 AND p_start_record.place_to != 58 THEN z.charterer_id
	                WHEN z.delivery_type != 213 THEN z.charterer_id 
	            ELSE 1 END)
--	отсечка NAK ставок ТК, по клиенту
                AND (CASE
                	WHEN COALESCE(z.client_id, 0) != 0 AND p_start_record.charterer_id = ANY(p_full_nak_idiotes) THEN COALESCE(p_start_record.client_id, 0)
                ELSE 1 END = CASE
                	WHEN COALESCE(z.client_id, 0) != 0 AND p_start_record.charterer_id = ANY(p_full_nak_idiotes) THEN COALESCE(z.client_id, 0)
                ELSE 1 END)

--	            AND COALESCE(z.is_alarm, 0) = COALESCE(NEW.is_alarm, 0)
--	            AND COALESCE(p_start_record.place_to_ext_id, 0) = COALESCE(z.place_from_ext_id, 0)
				;
    END IF;
	            
RETURN NEW;
END;
$body$ LANGUAGE plpgsql