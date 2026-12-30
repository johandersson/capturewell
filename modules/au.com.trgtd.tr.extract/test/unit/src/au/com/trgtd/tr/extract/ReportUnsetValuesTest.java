/*
 * Copyright (C) 2026 ThinkingRock contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.extract;

import java.io.StringWriter;
import org.junit.Test;
import static org.junit.Assert.*;
import tr.model.Data;
import tr.model.action.Action;
import tr.model.context.Context;
import tr.model.topic.Topic;

public class ReportUnsetValuesTest {

    @Test
    public void unsetValuesAreBlankInJasperData() throws Exception {
        Action action = new Action(new Data());
        StringWriter output = new StringWriter();

        ExtractAction.extractAction(action, output);

        String xml = output.toString();
        assertTrue(xml.contains("<topic></topic>"));
        assertTrue(xml.contains("<context></context>"));
        assertTrue(xml.contains("<time></time>"));
        assertTrue(xml.contains("<energy></energy>"));
        assertTrue(xml.contains("<priority></priority>"));
        assertFalse(xml.contains(">None<"));
    }

    @Test
    public void selectedAreaAndContextRemainVisible() throws Exception {
        Data data = new Data();
        Action action = new Action(data);
        Topic topic = new Topic(data.getNextID());
        topic.setName("Home");
        Context context = new Context(data.getNextID());
        context.setName("Desk");
        action.setTopic(topic);
        action.setContext(context);
        StringWriter output = new StringWriter();

        ExtractAction.extractAction(action, output);

        String xml = output.toString();
        assertTrue(xml.contains("<topic>Home</topic>"));
        assertTrue(xml.contains("<context>@Desk</context>"));
    }
}
