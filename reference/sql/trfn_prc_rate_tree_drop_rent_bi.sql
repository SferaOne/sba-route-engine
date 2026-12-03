CREATE OR REPLACE FUNCTION "public"."trfn_prc_rate_tree_drop_rent_bi" ()  RETURNS trigger
  VOLATILE
AS $body$
DECLARE
  p_charterer_id integer;
  p_transporter_id integer;
  p_base_place_from_id integer;
  p_base_place_to_id integer;
  p_min_date_to date;
  p_key varchar;
  p_result INTEGER;
BEGIN
	IF (215 = ANY(NEW.services)) IS TRUE AND NEW.drop_off_rate_id IS NULL THEN
		SELECT 
        	charterer_id,
			transporter_id,
			base_place_from_id,
			base_place_to_id,
			min_date_to,
			key,
			result
        INTO p_charterer_id, p_transporter_id, p_base_place_from_id
        	, p_base_place_to_id, p_min_date_to, p_key, p_result
		FROM logistic.fn_get_add_rate_id(NEW.key, NEW.ids, COALESCE(NEW.is_alarm, 0));
        
        NEW.charterer_id := p_charterer_id;
        NEW.transporter_id := p_transporter_id;
        NEW.base_place_from_id := p_base_place_from_id;
        NEW.base_place_to_id := p_base_place_to_id;
        NEW.drop_off_rate_id := p_result;
        NEW.is_auto := COALESCE(NEW.is_auto, 0); 
        NEW.tz_time := -1;
--        NEW.tz_time := fruityloops.fn_get_rate_tz_time_by_key(NEW.key);       
    ELSEIF (995 = ANY(NEW.services)) IS TRUE AND NEW.rent_rate_id IS NULL THEN
            	SELECT 
        			charterer_id,
					transporter_id,
					base_place_from_id,
					base_place_to_id,
					min_date_to,
					key,
					result
        		INTO p_charterer_id, p_transporter_id, p_base_place_from_id
        			, p_base_place_to_id, p_min_date_to, p_key, p_result
				FROM logistic.fn_get_add_rate_id(NEW.key, NEW.ids, COALESCE(NEW.is_alarm, 0))
       			LIMIT 1;
        
--        INSERT INTO backup.log(message) VALUES('p_key = '||NEW.key||'; services = '||array_to_string(NEW.services, ','));
        
        		NEW.charterer_id := p_charterer_id;
        		NEW.transporter_id := p_transporter_id;
		        NEW.base_place_from_id := p_base_place_from_id;
		        NEW.base_place_to_id := p_base_place_to_id;
		        NEW.rent_rate_id := p_result;  
		        NEW.is_auto := COALESCE(NEW.is_auto, 0);
                NEW.tz_time := -1;
--                NEW.tz_time := fruityloops.fn_get_rate_tz_time_by_key(NEW.key);  
        IF NEW.is_auto != 1 THEN
        	IF TG_TABLE_NAME = '__tmp_prc_rate_tree' THEN
	        	INSERT INTO __tmp_prc_rate_tree(sid, pid, date_from, date_to, valid, 
    	    		place_from, place_to, ids, places, path2, path, 
        	    	charterer_path, transporter_path, services, key, unit_type, is_drop_control,
            		charterer_id, transporter_id, base_place_from_id,base_place_to_id,
            		rent_rate_id, is_auto, is_alarm, tz_time, is_nak,  client_id, 
                    all_time, is_in_rate)
				SELECT 
			        	NEW.sid + a.result
			            , NEW.pid
			            , NEW.date_from
			            , NEW.date_to
			            , NEW.valid
			            , NEW.place_from
			            , NEW.place_to
			            , NEW.ids
			            , NEW.places
			            , NEW.path2
			            , NEW.path
			            , NEW.charterer_path, NEW.transporter_path, NEW.services
			            , md5(array_to_string(NEW.ids||ARRAY[result], ','))
			            , NEW.unit_type
			            , NEW.is_drop_control
	                    , a.charterer_id
	                    , a.transporter_id
	                    , a.base_place_from_id
	                    , a.base_place_to_id
	                    , a.result
	                    , 1
	                    , NEW.is_alarm
                        , -1
                        , NEW.is_nak
                        , NEW.client_id
                        , -1
                        , NEW.is_in_rate
--	                    , fruityloops.fn_get_rate_tz_time_by_key(NEW.key)
				FROM logistic.fn_get_add_rate_id(NEW.key, NEW.ids, COALESCE(NEW.is_alarm, 0)) a
		        WHERE NEW.rent_rate_id != a.result;
            END IF;
		END IF;
        
    END IF;

    
    RETURN NEW;
END;
$body$ LANGUAGE plpgsql