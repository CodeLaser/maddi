package io.codelaser.maddi.aapi.archive.libs.commonsconfiguration;
import java.util.List;
import java.util.Set;
import org.apache.commons.configuration.tree.*;
import io.codelaser.maddi.annotation.Container;
import io.codelaser.maddi.annotation.FinalFields;
import io.codelaser.maddi.annotation.Fluent;
import io.codelaser.maddi.annotation.Immutable;
import io.codelaser.maddi.annotation.ImmutableContainer;
import io.codelaser.maddi.annotation.Independent;
import io.codelaser.maddi.annotation.Modified;
import io.codelaser.maddi.annotation.NotModified;
import io.codelaser.maddi.annotation.UnmodifiableView;
import io.codelaser.maddi.annotation.method.GetSet;
import io.codelaser.maddi.annotation.rare.StaticSideEffects;
@Independent(absent = true)
public class OrgApacheCommonsConfigurationTree {
    public static final String PACKAGE_NAME = "org.apache.commons.configuration.tree";
    //public interface ConfigurationNode
    @FinalFields
    @Independent(absent = true)
    class ConfigurationNode$ {
        @Modified void addAttribute(@Independent(absent = true) @Modified ConfigurationNode arg0) { }
        @Modified void addChild(@Independent(absent = true) @Modified ConfigurationNode arg0) { }
        @Independent @NotModified protected Object clone() { return null; }
        @UnmodifiableView @Independent(absent = true) @NotModified
        ConfigurationNode getAttribute(int arg0) { return null; }
        @NotModified int getAttributeCount() { return 0; }
        @NotModified int getAttributeCount(String arg0) { return 0; }
        @UnmodifiableView @Independent(absent = true) @NotModified List getAttributes() { return null; }
        @UnmodifiableView @Independent(absent = true) @NotModified List getAttributes(String arg0) { return null; }
        @UnmodifiableView @Independent(absent = true) @NotModified
        ConfigurationNode getChild(int arg0) { return null; }
        @UnmodifiableView @Independent(absent = true) @NotModified List getChildren() { return null; }
        @UnmodifiableView @Independent(absent = true) @NotModified List getChildren(String arg0) { return null; }
        @NotModified int getChildrenCount() { return 0; }
        @NotModified int getChildrenCount(String arg0) { return 0; }
        @NotModified String getName() { return null; }
        @Independent(absent = true) @NotModified ConfigurationNode getParentNode() { return null; }
        @Independent(hc = true) @NotModified Object getReference() { return null; }
        @Independent(absent = true) @NotModified Object getValue() { return null; }
        @NotModified boolean isAttribute() { return false; }
        @NotModified boolean isDefined() { return false; }
        @Modified boolean removeAttribute(String arg0) { return false; }
        @Modified boolean removeAttribute(@Independent @Modified ConfigurationNode arg0) { return false; }
        @Modified void removeAttributes() { }
        @Modified boolean removeChild(String arg0) { return false; }
        @Modified boolean removeChild(@Independent @Modified ConfigurationNode arg0) { return false; }
        @Modified void removeChildren() { }
        @Modified void setAttribute(boolean arg0) { }
        @Modified void setName(String arg0) { }
        @Modified void setParentNode(@Independent(absent = true) @NotModified ConfigurationNode arg0) { }
        @Modified void setReference(@Independent(absent = true) @Modified Object arg0) { }
        @Modified void setValue(@Independent(absent = true) @Modified Object arg0) { }
        @Modified void visit(@Independent(absent = true) @Modified ConfigurationNodeVisitor arg0) { }
    }

    //public interface ConfigurationNodeVisitor
    @FinalFields
    @Independent
    class ConfigurationNodeVisitor$ {
        @NotModified boolean terminate() { return false; }
        @Modified void visitAfterChildren(@Independent @NotModified ConfigurationNode arg0) { }
        @Modified void visitBeforeChildren(@Independent @Modified ConfigurationNode arg0) { }
    }

    //public class ConfigurationNodeVisitorAdapter implements ConfigurationNodeVisitor
    @Immutable(hc = true)
    @Independent
    class ConfigurationNodeVisitorAdapter$ {
        ConfigurationNodeVisitorAdapter$() { }
        //override from org.apache.commons.configuration.tree.ConfigurationNodeVisitor
        @NotModified
        boolean terminate() { return false; }

        //override from org.apache.commons.configuration.tree.ConfigurationNodeVisitor
        @Modified
        void visitAfterChildren(@Independent @NotModified ConfigurationNode node) { }

        //override from org.apache.commons.configuration.tree.ConfigurationNodeVisitor
        @Modified
        void visitBeforeChildren(@Independent @Modified ConfigurationNode node) { }
    }

    //public class DefaultConfigurationKey
    @Container
    @Independent(absent = true)
    class DefaultConfigurationKey$ {
        //public class KeyIterator implements Iterator, Cloneable
        @Container
        @Independent
        class KeyIterator {
            KeyIterator() { }
            //override from java.lang.Object
            @UnmodifiableView @Independent @NotModified
            protected Object clone() { return null; }
            @UnmodifiableView @NotModified String currentKey() { return null; }
            @UnmodifiableView @NotModified String currentKey(boolean decorated) { return null; }
            @NotModified @GetSet("indexValue") int getIndex() { return 0; }
            @NotModified @GetSet("hasIndex") boolean hasIndex() { return false; }
            //override from java.util.Iterator
            @NotModified
            boolean hasNext() { return false; }
            @NotModified boolean isAttribute() { return false; }
            @NotModified boolean isPropertyKey() { return false; }
            //override from java.util.Iterator
            @UnmodifiableView @Independent @Modified
            Object next() { return null; }
            @UnmodifiableView @Modified String nextKey() { return null; }
            @UnmodifiableView @Modified String nextKey(boolean decorated) { return null; }
            //override from java.util.Iterator
            @NotModified
            void remove() { }
        }
        DefaultConfigurationKey$(@Independent(absent = true) @NotModified DefaultExpressionEngine engine) { }
        DefaultConfigurationKey$(@Independent(absent = true) @NotModified DefaultExpressionEngine engine, String key) { }
        @Fluent @Independent @Modified DefaultConfigurationKey append(String property) { return null; }
        @Fluent @Independent @Modified DefaultConfigurationKey append(String property, boolean escape) { return null; }
        @Fluent @Independent @Modified DefaultConfigurationKey appendAttribute(String attr) { return null; }
        @Fluent @Independent @Modified DefaultConfigurationKey appendIndex(int index) { return null; }
        @UnmodifiableView @NotModified String attributeName(String key) { return null; }
        @UnmodifiableView @NotModified String constructAttributeKey(String key) { return null; }
        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified Object c) { return false; }

        @Independent(absent = true) @NotModified @GetSet("expressionEngine")
        DefaultExpressionEngine getExpressionEngine() { return null; }

        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }
        @NotModified boolean isAttributeKey(String key) { return false; }
        @Independent @NotModified DefaultConfigurationKey.KeyIterator iterator() { return null; }
        @NotModified int length() { return 0; }
        @Modified
        void setExpressionEngine(@Independent(absent = true) @NotModified DefaultExpressionEngine expressionEngine) { }
        @Modified void setLength(int len) { }
        //override from java.lang.Object
        @UnmodifiableView @NotModified
        public String toString() { return null; }
        @UnmodifiableView @NotModified String trim(String key) { return null; }
        @UnmodifiableView @NotModified String trimLeft(String key) { return null; }
        @UnmodifiableView @NotModified String trimRight(String key) { return null; }
    }

    //public class DefaultConfigurationNode implements ConfigurationNode, Cloneable
    @Independent(absent = true)
    class DefaultConfigurationNode$ {
        DefaultConfigurationNode$() { }
        DefaultConfigurationNode$(String name) { }
        DefaultConfigurationNode$(String name, @Independent(hc = true) @Modified Object value) { }
        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @Modified
        void addAttribute(@Independent(absent = true) @Modified ConfigurationNode attr) { }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @Modified
        void addChild(@Independent(absent = true) @Modified ConfigurationNode child) { }

        //override from java.lang.Object, org.apache.commons.configuration.tree.ConfigurationNode
        @Independent @NotModified
        protected Object clone() { return null; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @UnmodifiableView @Independent(absent = true) @NotModified
        ConfigurationNode getAttribute(int index) { return null; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @NotModified
        int getAttributeCount() { return 0; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @NotModified
        int getAttributeCount(String name) { return 0; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @UnmodifiableView @Independent(absent = true) @NotModified
        List getAttributes() { return null; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @UnmodifiableView @Independent(absent = true) @NotModified
        List getAttributes(String name) { return null; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @UnmodifiableView @Independent(absent = true) @NotModified
        ConfigurationNode getChild(int index) { return null; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @UnmodifiableView @Independent(absent = true) @NotModified
        List getChildren() { return null; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @UnmodifiableView @Independent(absent = true) @NotModified
        List getChildren(String name) { return null; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @NotModified
        int getChildrenCount() { return 0; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @NotModified
        int getChildrenCount(String name) { return 0; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @NotModified @GetSet("name")
        String getName() { return null; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @Independent(absent = true) @NotModified @GetSet("parent")
        ConfigurationNode getParentNode() { return null; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @Independent(hc = true) @NotModified @GetSet("reference")
        Object getReference() { return null; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @Independent(absent = true) @NotModified @GetSet("value")
        Object getValue() { return null; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @NotModified @GetSet("attribute")
        boolean isAttribute() { return false; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @NotModified
        boolean isDefined() { return false; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @Modified
        boolean removeAttribute(String name) { return false; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @Modified
        boolean removeAttribute(@Independent @Modified ConfigurationNode node) { return false; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @Modified
        void removeAttributes() { }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @Modified
        boolean removeChild(String childName) { return false; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @Modified
        boolean removeChild(@Independent @Modified ConfigurationNode child) { return false; }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @Modified
        void removeChildren() { }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @Modified
        void setAttribute(boolean f) { }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @Modified
        void setName(String name) { }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @Modified @GetSet("parent")
        void setParentNode(@Independent(absent = true) @NotModified ConfigurationNode parent) { }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @Modified @GetSet("reference")
        void setReference(@Independent(absent = true) @Modified Object reference) { }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @Modified @GetSet("value")
        void setValue(@Independent(absent = true) @Modified Object val) { }

        //override from org.apache.commons.configuration.tree.ConfigurationNode
        @Modified
        void visit(@Independent(absent = true) @Modified ConfigurationNodeVisitor visitor) { }
    }

    //public class DefaultExpressionEngine implements ExpressionEngine
    @Independent
    class DefaultExpressionEngine$ {
        static final String DEFAULT_ATTRIBUTE_END = null;
        static final String DEFAULT_ATTRIBUTE_START = null;
        static final String DEFAULT_ESCAPED_DELIMITER = null;
        static final String DEFAULT_INDEX_END = null;
        static final String DEFAULT_INDEX_START = null;
        static final String DEFAULT_PROPERTY_DELIMITER = null;
        DefaultExpressionEngine$() { }
        @NotModified @GetSet("attributeEnd") String getAttributeEnd() { return null; }
        @NotModified @GetSet("attributeStart") String getAttributeStart() { return null; }
        @NotModified @GetSet("escapedDelimiter") String getEscapedDelimiter() { return null; }
        @NotModified @GetSet("indexEnd") String getIndexEnd() { return null; }
        @NotModified @GetSet("indexStart") String getIndexStart() { return null; }
        @NotModified @GetSet("propertyDelimiter") String getPropertyDelimiter() { return null; }
        //override from org.apache.commons.configuration.tree.ExpressionEngine
        @UnmodifiableView @NotModified
        String nodeKey(@Independent @NotModified ConfigurationNode node, String parentKey) { return null; }

        //override from org.apache.commons.configuration.tree.ExpressionEngine
        @Independent @NotModified
        NodeAddData prepareAdd(@Independent(hcReturnValue = true) @Modified ConfigurationNode root, String key) { return null; }

        //override from org.apache.commons.configuration.tree.ExpressionEngine
        @Independent @NotModified
        List query(@Independent(hcReturnValue = true) @NotModified ConfigurationNode root, String key) { return null; }
        @Modified @GetSet("attributeEnd") void setAttributeEnd(String attributeEnd) { }
        @Modified @GetSet("attributeStart") void setAttributeStart(String attributeStart) { }
        @Modified @GetSet("escapedDelimiter") void setEscapedDelimiter(String escapedDelimiter) { }
        @Modified @GetSet("indexEnd") void setIndexEnd(String indexEnd) { }
        @Modified @GetSet("indexStart") void setIndexStart(String indexStart) { }
        @Modified @GetSet("propertyDelimiter") void setPropertyDelimiter(String propertyDelimiter) { }
    }

    //public interface ExpressionEngine
    @Immutable(hc = true)
    @Independent
    class ExpressionEngine$ {
        @UnmodifiableView @NotModified
        String nodeKey(@Independent @NotModified ConfigurationNode arg0, String arg1) { return null; }

        @Independent @NotModified
        NodeAddData prepareAdd(@Independent(hcReturnValue = true) @Modified ConfigurationNode arg0, String arg1) { return null; }

        @Independent @NotModified
        List query(@Independent(hcReturnValue = true) @NotModified ConfigurationNode arg0, String arg1) { return null; }
    }

    //public class NodeAddData
    @Independent(absent = true)
    class NodeAddData$ {
        NodeAddData$() { }
        NodeAddData$(@Independent(absent = true) @Modified ConfigurationNode parent, String nodeName) { }
        @Modified void addPathNode(String nodeName) { }
        @NotModified @GetSet("newNodeName") String getNewNodeName() { return null; }
        @Independent(absent = true) @NotModified @GetSet("parent") ConfigurationNode getParent() { return null; }
        @UnmodifiableView @Independent(absent = true) @NotModified List getPathNodes() { return null; }
        @NotModified @GetSet("attribute") boolean isAttribute() { return false; }
        @Modified @GetSet("attribute") void setAttribute(boolean attribute) { }
        @Modified @GetSet("newNodeName") void setNewNodeName(String newNodeName) { }
        @Modified @GetSet("parent") void setParent(@Independent(absent = true) @Modified ConfigurationNode parent) { }
    }

    //public abstract class NodeCombiner
    @Container
    @Independent(absent = true)
    class NodeCombiner$ {
        NodeCombiner$() { }
        @Modified void addListNode(String nodeName) { }
        @Independent @NotModified
        ConfigurationNode combine(
            @Independent(hcReturnValue = true) @NotModified ConfigurationNode arg0,
            @Independent(hcReturnValue = true) @NotModified ConfigurationNode arg1) { return null; }
        @UnmodifiableView @Independent(absent = true) @NotModified Set getListNodes() { return null; }
        @NotModified boolean isListNode(@Independent @NotModified ConfigurationNode node) { return false; }
    }

    //public class OverrideCombiner extends NodeCombiner
    @Independent(absent = true)
    class OverrideCombiner$ {
        OverrideCombiner$() { }
        //override from org.apache.commons.configuration.tree.NodeCombiner
        @Independent @NotModified

        ConfigurationNode combine(
            @Independent(hcReturnValue = true) @NotModified ConfigurationNode node1,
            @Independent(hcReturnValue = true) @NotModified ConfigurationNode node2) { return null; }
    }

    //public class UnionCombiner extends NodeCombiner
    @Container
    @Independent(absent = true)
    class UnionCombiner$ {
        UnionCombiner$() { }
        //override from org.apache.commons.configuration.tree.NodeCombiner
        @Independent @NotModified

        ConfigurationNode combine(
            @Independent(hcReturnValue = true) @NotModified ConfigurationNode node1,
            @Independent(hcReturnValue = true) @NotModified ConfigurationNode node2) { return null; }
    }

    //public class ViewNode extends DefaultConfigurationNode
    @Independent(absent = true)
    class ViewNode$ {
        ViewNode$() { }
        //override from org.apache.commons.configuration.tree.ConfigurationNode, org.apache.commons.configuration.tree.DefaultConfigurationNode
        @Modified
        void addAttribute(@Independent(absent = true) @Modified ConfigurationNode attr) { }

        //override from org.apache.commons.configuration.tree.ConfigurationNode, org.apache.commons.configuration.tree.DefaultConfigurationNode
        @Modified
        void addChild(@Independent(absent = true) @Modified ConfigurationNode child) { }
        @Modified void appendAttributes(@Independent @NotModified ConfigurationNode source) { }
        @Modified void appendChildren(@Independent @NotModified ConfigurationNode source) { }
    }
}
