package io.codelaser.maddi.aapi.archive.libs.commonsconfiguration;
import java.util.List;
import java.util.Locale;
import org.apache.commons.configuration.tree.ConfigurationNode;
import org.apache.commons.configuration.tree.NodeAddData;
import org.apache.commons.jxpath.ri.QName;
import org.apache.commons.jxpath.ri.model.NodePointer;
import io.codelaser.maddi.annotation.Container;
import io.codelaser.maddi.annotation.FinalFields;
import io.codelaser.maddi.annotation.Immutable;
import io.codelaser.maddi.annotation.Independent;
import io.codelaser.maddi.annotation.Modified;
import io.codelaser.maddi.annotation.NotModified;
import io.codelaser.maddi.annotation.UnmodifiableView;
import io.codelaser.maddi.annotation.method.GetSet;
import io.codelaser.maddi.annotation.rare.StaticSideEffects;
@Independent(absent = true)
public class OrgApacheCommonsConfigurationTreeXpath {
    public static final String PACKAGE_NAME = "org.apache.commons.configuration.tree.xpath";
    //public class ConfigurationNodePointerFactory implements NodePointerFactory
    @FinalFields
    @Independent
    class ConfigurationNodePointerFactory$ {
        static final int CONFIGURATION_NODE_POINTER_FACTORY_ORDER = 0;
        ConfigurationNodePointerFactory$() { }
        //override from org.apache.commons.jxpath.ri.model.NodePointerFactory
        @Independent @NotModified

        NodePointer createNodePointer(
            @Independent @NotModified QName name,
            @Independent(dependentReturnValue = true) @Modified Object bean,
            @Independent @NotModified Locale locale) { return null; }

        //override from org.apache.commons.jxpath.ri.model.NodePointerFactory
        @Independent @NotModified

        NodePointer createNodePointer(
            @Independent @NotModified NodePointer parent,
            @Independent @NotModified QName name,
            @Independent(dependentReturnValue = true) @Modified Object bean) { return null; }

        //override from org.apache.commons.jxpath.ri.model.NodePointerFactory
        @NotModified
        int getOrder() { return 0; }
    }

    //public class XPathExpressionEngine implements ExpressionEngine
    @Immutable(hc = true)
    @Independent
    class XPathExpressionEngine$ {
        XPathExpressionEngine$() { }
        //override from org.apache.commons.configuration.tree.ExpressionEngine
        @UnmodifiableView @NotModified
        String nodeKey(@Independent @NotModified ConfigurationNode node, String parentKey) { return null; }

        //override from org.apache.commons.configuration.tree.ExpressionEngine
        @Independent @NotModified
        NodeAddData prepareAdd(@Independent(hcReturnValue = true) @NotModified ConfigurationNode root, String key) { return null; }

        //override from org.apache.commons.configuration.tree.ExpressionEngine
        @Independent @NotModified
        List query(@Independent(hcReturnValue = true) @NotModified ConfigurationNode root, String key) { return null; }
    }
}
