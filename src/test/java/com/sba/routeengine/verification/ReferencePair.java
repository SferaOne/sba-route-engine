package com.sba.routeengine.verification;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;

/**
 * A loaded reference pair: the request object and the expected result array.
 *
 * @param request  parsed and validated request JSON object
 * @param expected parsed and validated expected result array
 */
record ReferencePair(JsonNode request, ArrayNode expected) {
}
