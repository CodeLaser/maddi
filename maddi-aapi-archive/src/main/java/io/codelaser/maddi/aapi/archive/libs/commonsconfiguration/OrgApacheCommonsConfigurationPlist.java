package io.codelaser.maddi.aapi.archive.libs.commonsconfiguration;
import java.io.File;
import java.io.Reader;
import java.io.Writer;
import java.net.URL;
import org.apache.commons.configuration.HierarchicalConfiguration;
import org.apache.commons.configuration.plist.XMLPropertyListConfiguration;
import io.codelaser.maddi.annotation.Container;
import io.codelaser.maddi.annotation.Independent;
import io.codelaser.maddi.annotation.Modified;
import io.codelaser.maddi.annotation.NotModified;
import io.codelaser.maddi.annotation.method.GetSet;
import io.codelaser.maddi.annotation.rare.StaticSideEffects;
@Independent(absent = true)
public class OrgApacheCommonsConfigurationPlist {
    public static final String PACKAGE_NAME = "org.apache.commons.configuration.plist";
    //public class PropertyListConfiguration extends AbstractHierarchicalFileConfiguration
    @Independent(absent = true)
    class PropertyListConfiguration$ {
        PropertyListConfiguration$() { }
        @StaticSideEffects PropertyListConfiguration$(String fileName) { }
        @StaticSideEffects PropertyListConfiguration$(@Independent @NotModified File file) { }
        @StaticSideEffects PropertyListConfiguration$(@Independent @NotModified URL url) { }
        PropertyListConfiguration$(@Independent @NotModified HierarchicalConfiguration c) { }
        //override from org.apache.commons.configuration.AbstractHierarchicalFileConfiguration, org.apache.commons.configuration.FileConfiguration
        @Modified
        void load(@Independent @Modified Reader in) { }

        //override from org.apache.commons.configuration.AbstractHierarchicalFileConfiguration, org.apache.commons.configuration.FileConfiguration
        @Modified
        void save(@Independent @Modified Writer out) { }
    }

    //public class XMLPropertyListConfiguration extends AbstractHierarchicalFileConfiguration
    @Independent(absent = true)
    class XMLPropertyListConfiguration$ {
        //public static class ArrayNode extends PListNode
        @Container
        @Independent(absent = true)
        class ArrayNode {
            ArrayNode() { }
            //override from org.apache.commons.configuration.plist.XMLPropertyListConfiguration.PListNode
            @Modified
            void addValue(@Independent(hc = true) @NotModified Object value) { }

            //override from org.apache.commons.configuration.tree.ConfigurationNode, org.apache.commons.configuration.tree.DefaultConfigurationNode
            @Independent(absent = true) @NotModified @GetSet("list")
            Object getValue() { return null; }
        }

        //public static class PListNode extends Node
        @Independent(absent = true)
        class PListNode {
            PListNode() { }
            @Modified void addDataValue(String value) { }
            @Modified void addDateValue(String value) { }
            @Modified void addFalseValue() { }
            @Modified void addIntegerValue(String value) { }
            @Modified void addList(@Independent(hc = true) @Modified XMLPropertyListConfiguration.ArrayNode node) { }
            @Modified void addRealValue(String value) { }
            @Modified void addTrueValue() { }
            @Modified void addValue(@Independent(hc = true) @Modified Object value) { }
        }
        XMLPropertyListConfiguration$() { }
        @StaticSideEffects XMLPropertyListConfiguration$(String fileName) { }
        @StaticSideEffects XMLPropertyListConfiguration$(@Independent @NotModified File file) { }
        @StaticSideEffects XMLPropertyListConfiguration$(@Independent @NotModified URL url) { }
        XMLPropertyListConfiguration$(@Independent @NotModified HierarchicalConfiguration c) { }
        //override from org.apache.commons.configuration.AbstractHierarchicalFileConfiguration, org.apache.commons.configuration.FileConfiguration
        @Modified
        void load(@Independent @Modified Reader in) { }

        //override from org.apache.commons.configuration.AbstractHierarchicalFileConfiguration, org.apache.commons.configuration.FileConfiguration
        @Modified
        void save(@Independent @Modified Writer out) { }
    }
}
