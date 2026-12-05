module io.codelaser.maddi.inspection.api {
    requires io.codelaser.maddi.support;
    requires io.codelaser.maddi.cst.api;
    requires io.codelaser.maddi.util;

    requires org.slf4j;

    exports io.codelaser.maddi.inspection.api.byname;
    exports io.codelaser.maddi.inspection.api.frontend;
    exports io.codelaser.maddi.inspection.api.integration;
    exports io.codelaser.maddi.inspection.api.parser;
    exports io.codelaser.maddi.inspection.api.resource;
    exports io.codelaser.maddi.inspection.api.util;

    // the front ends of other source languages, loaded at run time from a directory (SourceFrontEnds)
    uses io.codelaser.maddi.inspection.api.frontend.SourceFrontEnd;
}