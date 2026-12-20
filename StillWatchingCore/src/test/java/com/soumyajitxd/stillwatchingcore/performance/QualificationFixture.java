// Copyright 2026 SoumyajitXD
// SPDX-License-Identifier: Apache-2.0
package com.soumyajitxd.stillwatchingcore.performance;

import com.soumyajitxd.stillwatchingcore.quest.definition.*;
import java.util.List;

public final class QualificationFixture {
    public static QuestDefinition quest(String id, String parent, String filter, int count) {
        return QuestDefinitionParser.parseQuest("""
                {"schema_version":1,"id":"stillwatchingcore:%s","chapter":"stillwatchingcore:fixture",
                "title":"Fixture","description":"Delivery and inventory","icon":{"item":"minecraft:torch"},
                "dependencies":[%s],"objectives":[{"id":"obj","type":"stillwatchingcore:inventory_count",
                %s,"count":%d}],"rewards":[
                {"id":"p","type":"stillwatchingcore:xp_points","amount":12},
                {"id":"i","type":"stillwatchingcore:item","item":"minecraft:stone","count":4},
                {"id":"l","type":"stillwatchingcore:xp_levels","amount":2}],
                "layout":{"x":1,"y":1,"size":1}}
                """.formatted(id,parent,filter,count),"offline");
    }

    public static QuestRegistrySnapshot snapshot(int revision) {
        var chapter = QuestDefinitionParser.parseChapter("""
                {"schema_version":1,"id":"stillwatchingcore:fixture","title":"Fixture","order_index":0,
                "icon":{"item":"minecraft:torch"}}
                ""","offline");
        String stone = "\"item\":\"minecraft:stone\"";
        return new QuestRegistrySnapshot(revision,List.of(chapter),
                List.of(quest("a","",stone,8),quest("b","\"stillwatchingcore:a\"",stone,6),
                        quest("c","",stone,12)),List.of());
    }
}
