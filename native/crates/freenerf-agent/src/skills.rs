const SKILLS: &[(&str, &str, &str, &str)] = &[
    (
        "code-changes",
        "Diagnose and make small, verified code changes.",
        "fix, bug, debug, error, failing, implement, change code, edit, refactor, code, tests, add",
        include_str!("../../../../src/freenerf/skills/code-changes/SKILL.md"),
    ),
    (
        "request-understanding",
        "Turn informal requests into an accurate, bounded outcome.",
        "request, please, want, need, make it, improve, update, build, create, explain, search, question, where, why, how, inspect, investigate, check, prompt",
        include_str!("../../../../src/freenerf/skills/request-understanding/SKILL.md"),
    ),
    (
        "interface-design",
        "Improve application interfaces coherently and accessibly.",
        "ui, ux, interface, screen, layout, design, material, animation, settings, chat",
        include_str!("../../../../src/freenerf/skills/interface-design/SKILL.md"),
    ),
    (
        "image-output",
        "Generate requested images and make their results visible.",
        "image, picture, illustration, logo, icon, artwork, visual asset, generate a",
        include_str!("../../../../src/freenerf/skills/image-output/SKILL.md"),
    ),
];

pub fn for_request(request: &str) -> String {
    let request = request.to_lowercase();
    let mut matched: Vec<_> = SKILLS
        .iter()
        .filter_map(|(name, description, triggers, content)| {
            let score = triggers
                .split(',')
                .filter(|trigger| request.contains(trigger.trim()))
                .count();
            (score > 0).then_some((score, *name, *description, *content))
        })
        .collect();
    matched.sort_by(|left, right| right.0.cmp(&left.0).then_with(|| left.1.cmp(right.1)));
    if matched.is_empty() {
        return String::new();
    }

    let mut prompt = String::from(
        "REQUEST-MATCHED AGENT SKILLS:\n\
         Apply only the following relevant, concise workflows. They supplement the system \
         rules and do not override safety or user constraints.",
    );
    for (_, name, description, content) in matched.into_iter().take(2) {
        prompt.push_str(&format!(
            "\n\n## {name}: {description}\n\n{}",
            body(content)
        ));
    }
    prompt
}

fn body(skill: &str) -> &str {
    skill
        .strip_prefix("---")
        .and_then(|frontmatter| frontmatter.split_once("---"))
        .map_or(skill, |(_, content)| content)
        .trim()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn selects_only_relevant_skills() {
        let instructions = for_request("Please fix the UI");
        assert!(instructions.contains("## code-changes:"));
        assert!(instructions.contains("## interface-design:"));
        assert!(!instructions.contains("## image-output:"));
        assert!(!instructions.contains("freenerf-triggers:"));
    }

    #[test]
    fn selects_image_skill_for_visual_requests() {
        let instructions = for_request("Create a logo");
        assert!(instructions.contains("## image-output:"));
    }

    #[test]
    fn selects_relevance_guidance_for_location_questions() {
        let instructions = for_request("Where is this setting stored?");
        assert!(instructions.contains("## request-understanding:"));
        assert!(instructions.contains("Search narrowly"));
    }
}
