package br.com.aurora.claims.adapters.roadside;

import br.com.aurora.claims.application.RoadsideAssistance;
import br.com.aurora.claims.domain.ClaimId;

/** Adapter: logs the tow it would ask for. The real partner arrives with its MCP server, in module 11. */
public final class LoggingRoadsideAssistance implements RoadsideAssistance {

    private static final System.Logger LOG = System.getLogger(LoggingRoadsideAssistance.class.getName());

    @Override
    public void dispatchTow(ClaimId claim, String plate) {
        LOG.log(System.Logger.Level.INFO, "Tow requested for claim {0}", claim.value());
    }
}
