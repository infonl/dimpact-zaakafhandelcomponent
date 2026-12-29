---
description: Determine the current sprint goals based on the stories in the spint.
---

Report the current sprint goals based on the stories in the sprint.

---

**Input**: The argument after `/jira:sprint-goals` is the name of the sprint (e.g., `/jira:sprint-goals Sprint 5`). If omitted, check if it can be inferred from conversation context or project context. If vague or ambiguous you MUST prompt for the sprint name.

**Steps**

1. **If no input provided, ask what sprint this relates to**

   Use the **AskUserQuestion tool** (open-ended, no preset options) to ask:
   > "What sprint do you want determine the goals for? Please provide the sprint name."

   **IMPORTANT**: Do NOT proceed without a sprint name.

2. **Lookup this sprint using Atlassian MCP**

   Use the MCP Atlassian tool to find the sprint by name and get its details, including the stories assigned to it.

3. **Read the current sprint goals**

   If the sprint already has defined goals, read report them AND SKIP Step 4 - these are the official goals for the sprint.
   ONLY if the sprint has NO defined goals, proceed to analyze the stories including the parents these stories belong to (e.g., epics, initiatives) to determine the goals.

4. **Summarize sprint goals from story information**

   Based on the stories in the sprint, summarize the goals for the sprint. Consider:
   - The themes of the stories (e.g., "user authentication", "payment integration")
   - The parent epics or initiatives these stories belong to, as they often indicate higher-level goals
   - Any patterns in the story descriptions or titles that indicate common objectives

   Limit the goals to a MAX of 5, and make them clear and concise.
   Use Dutch and avoid technical jargon, focus on the value delivered to the user or business.

**Output**

After determining the sprint goals, report them in a clear and concise manner. The output should list MAX 5 goals. If the sprint already had defined goals, report those as the official goals.
Use Dutch and avoid technical jargon, focus on the value delivered to the user or business.
