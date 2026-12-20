#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""单源生成脚本：以 SKILL.md 与 references 为唯一规则源，
生成 global-redlines.md（技能根）与 assets/qyguifan-单文件合并版.md（技能内附件）。
规则原文不改写；改规则只改 SKILL.md 与 references，然后运行本脚本。
用法：python3 scripts/build.py
"""
import os, re

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)                          # qyguifan/
REF = os.path.join(ROOT, 'references')
ASSETS = os.path.join(ROOT, 'assets')                 # 产物落技能内，不污染上级目录

TITLES = {
    'project-lib': '根目录、结构与项目库文档',
    'source-docs': '源码文档与测试调试',
    'tools': '工具索引',
    'release': '版本、归档与备份',
    'ui': 'UI 统一',
    'memory': '长期记忆',
    'closing': '收尾清单与速记',
}
ORDER = ['project-lib', 'source-docs', 'tools', 'release', 'ui', 'memory', 'closing']
CN = ['一', '二', '三', '四', '五', '六', '七', '八', '九']


def read(p):
    with open(p, encoding='utf-8') as f:
        return f.read()


def skill_body():
    return read(os.path.join(ROOT, 'SKILL.md')).split('---', 2)[2].strip()


def sections(body):
    out, cur, buf = {}, None, []
    for line in body.splitlines():
        if line.startswith('## '):
            if cur is not None:
                out[cur] = '\n'.join(buf).strip()
            cur, buf = line[3:].strip(), []
        elif cur is not None:
            buf.append(line)
    if cur is not None:
        out[cur] = '\n'.join(buf).strip()
    return out


def sec(secmap, prefix):
    for k, v in secmap.items():
        if k.startswith(prefix):
            return v
    raise AssertionError('缺少章节：%s' % prefix)


def rewrite_refs(text):
    """合并版内部引用改为章节指引，避免指空。"""
    # 叙述性自指（非路径形式）先替换，否则会残留指向不存在的 references / 兜底文件
    text = text.replace('细则原文在 references，到达环节再读，规则不变。',
                        '细则见本文件后续各章节，到达环节再读，规则不变。')
    # 合并版是粘贴件，没有"技能不可用"这个前提，整句删除而不是改指向
    text = text.replace('技能不可用时按全局兜底红线执行，细则从简。', '')
    text = re.sub(r'读 references/([\w-]+)\.md',
                  lambda m: '见本文件《%s》章节' % TITLES[m.group(1)], text)
    text = re.sub(r'references/([\w-]+)\.md',
                  lambda m: '本文件《%s》章节' % TITLES[m.group(1)], text)
    for a, b in [('》章节 与', '》章节与'), ('》章节 的', '》章节的'),
                 ('》章节 ，', '》章节，'), ('》章节 。', '》章节。'),
                 ('》章节 逐', '》章节逐'), ('》章节 按', '》章节按'),
                 ('按 本文件', '按本文件'), ('读 本文件', '读本文件')]:
        text = text.replace(a, b)
    return text


def first_bullet(text):
    for line in text.splitlines():
        if line.strip().startswith('- '):
            return line.strip()
    raise AssertionError('未找到 bullet')


def build_global(secmap):
    parts = ['Qyguifan 全局兜底红线']
    n = 0
    for title, prefix in [('模式', '模式'), ('三条硬规则（不可豁免）', '三条硬规则'),
                          ('行为边界（用户可豁免）', '行为边界'), ('开工顺序', '开工顺序')]:
        parts.append('%s、%s\n%s' % (CN[n], title, sec(secmap, prefix))); n += 1

    closing = read(os.path.join(REF, 'closing.md'))
    suji = closing.split('## 速记')[1].strip()
    parts.append('%s、目录速记\n%s' % (CN[n], suji)); n += 1

    rel = read(os.path.join(REF, 'release.md'))
    ver = first_bullet(rel.split('## 版本')[1].split('## ')[0])
    arc = first_bullet(rel.split('## 归档')[1].split('## ')[0])
    arc2 = [l.strip() for l in rel.split('## 归档')[1].split('## ')[0].splitlines() if l.strip().startswith('- ')][1]
    bak = first_bullet(rel.split('## 备份')[1].split('## ')[0])
    parts.append('%s、版本归档备份要点\n%s\n%s\n%s\n%s' % (CN[n], ver, arc, arc2, bak)); n += 1

    routing = ('建目录、写文档、工具索引、版本归档备份、UI、长期记忆、收尾各环节，读 qyguifan 技能对应细则执行。'
               '技能不可用时按本文件原则执行，细则从简。'
               '交接恢复第一动作读 开发过程恢复.md，读不到先排查、如实说明，不凭记忆硬续。')
    parts.append('%s、路由与降级\n%s' % (CN[n], routing))
    text = '\n\n'.join(parts) + '\n'
    assert len(text.strip()) <= 2000, '兜底红线超 2000 字：%d' % len(text.strip())
    return text


def build_merged(body):
    head = ('# Qyguifan 单文件合并版\n\n'
            '本文件供不支持技能目录的平台一次性粘贴使用，含常驻核心与全部细则章节，规则与原版一致。'
            '本文件自包含，按对应章节执行即可，无需另读规范文件；文中提到的细则名称均指本文件后续章节。'
            '支持技能目录的平台请使用 qyguifan 技能，不要粘贴本文件。\n')
    chunks = [head, rewrite_refs(body)]
    for key in ORDER:
        chunks.append(rewrite_refs(read(os.path.join(REF, key + '.md')).strip()))
    return '\n\n---\n\n'.join(chunks) + '\n'


def main():
    body = skill_body()
    secmap = sections(body)
    g = build_global(secmap)
    m = build_merged(body)
    os.makedirs(ASSETS, exist_ok=True)
    with open(os.path.join(ROOT, 'global-redlines.md'), 'w', encoding='utf-8') as f:
        f.write(g)
    with open(os.path.join(ASSETS, 'qyguifan-单文件合并版.md'), 'w', encoding='utf-8') as f:
        f.write(m)
    # 自检
    assert not re.search(r'references/[\w-]+\.md', m), '合并版仍含外部路径引用'
    assert 'references' not in m, '合并版仍提及 references 目录'
    assert '全局兜底红线' not in m, '合并版仍指向兜底文件'
    assert '技能不可用' not in m, '合并版仍保留技能降级前提'
    assert '技能不可用时按本文件原则执行' in g, '兜底缺降级句'
    for key in ORDER:
        assert os.path.exists(os.path.join(REF, key + '.md')), '缺细则文件：%s' % key
    for ref in re.findall(r'references/([\w-]+)\.md', body):
        assert ref in TITLES, '路由指向不存在的细则：%s' % ref
    print('global-redlines.md 字符:', len(g.strip()), '(≤2000)')
    print('单文件合并版 字符:', len(m))
    print('自检: 合并版无外部引用 / 兜底含降级 / 路由无断链 全部通过')


if __name__ == '__main__':
    main()
