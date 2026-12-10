/** 静态法律页面的章节结构（用户协议 / 隐私政策共用） */
export interface LegalSection {
  title: string
  paragraphs?: string[]
  items?: string[]
}
