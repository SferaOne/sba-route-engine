    function getRateList($_param){
      try {
      if (isset($_param['token'])){
          if (isset($_param['client_id']))
              $_dbw = new dataWrapper('SELECT fruityloops.fn_get_ratelist_json(\'' .
                  $_param['on_date'] . '\'::date, ' .
                  $_param['place_to'] . ', \'' .
                  $_param['place_from'] . '\', ' .
                  $_param['unit_code'] . ', ' .
                  $_param['client_id'] .', 0, \''.
                  $_param['token'].'\') AS result', '', true);
          else
              $_dbw = new dataWrapper('SELECT fruityloops.fn_get_ratelist_json(\'' .
                  $_param['on_date'] . '\'::date, ' .
                  $_param['place_to'] . ', \'' .
                  $_param['place_from'] . '\', ' .
                  $_param['unit_code']. ', -99, 0, \''.
                  $_param['token'].'\') AS result', '', true);
      } else {
          if (isset($_param['client_id']))
              $_dbw = new dataWrapper('SELECT fruityloops.fn_get_ratelist_json(\'' .
                  $_param['on_date'] . '\'::date, ' .
                  $_param['place_to'] . ', \'' .
                  $_param['place_from'] . '\', ' .
                  $_param['unit_code'] . ', ' .
                  $_param['client_id'] . ') AS result', '', true);
          else
              $_dbw = new dataWrapper('SELECT fruityloops.fn_get_ratelist_json(\'' .
                  $_param['on_date'] . '\'::date, ' .
                  $_param['place_to'] . ', \'' .
                  $_param['place_from'] . '\', ' .
                  $_param['unit_code'] . ') AS result', '', true);
      }
          $_dbw->setResultType(emi_res_type::rtARRAY);
          $_data = $_dbw->getData();
          $this->_result = json_encode(
              array(
                  'error' => 0,
                  'message' => $_data[0]['result'],
                  'emessage' => ''
              )
          );
      } catch (Exception $e) {
          $this->_result = json_encode(
              array(
                  'error' => 1,
                  'message' => 'При обращении к сервису возникли ошибки!',
                  'emessage' => $e->getMessage()
              )
          );
      }
    }