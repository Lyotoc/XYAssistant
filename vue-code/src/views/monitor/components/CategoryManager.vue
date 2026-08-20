<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { getCategoryList, saveCategory, deleteCategory } from '@/api/monitor'
import type { MonitorCategory } from '@/api/monitor'

const categories = ref<MonitorCategory[]>([])
const showForm = ref(false)
const editing = ref<MonitorCategory | null>(null)
const formName = ref('')
const formError = ref('')

const load = async () => { try { const res = await getCategoryList(); if (res.code === 200) categories.value = res.data as any } catch {} }

const openCreate = () => { editing.value = null; formName.value = ''; formError.value = ''; showForm.value = true }
const openEdit = (c: MonitorCategory) => { editing.value = c; formName.value = c.name; formError.value = ''; showForm.value = true }
const closeForm = () => { showForm.value = false; editing.value = null }

const handleSubmit = async () => {
  if (!formName.value.trim()) { formError.value = '请输入分类名称'; return }
  formError.value = ''
  try {
    await saveCategory({ id: editing.value?.id, name: formName.value.trim() })
    closeForm(); load()
  } catch { formError.value = '保存失败' }
}

const handleDelete = async (id: number) => {
  if (!confirm('确定删除此分类？')) return
  try { await deleteCategory(id); load() } catch {}
}

onMounted(load)
</script>

<template>
  <div class="category-section">
    <div class="section-header"><h3>分类管理</h3><button class="add-btn" @click="openCreate">+ 新建分类</button></div>
    <div v-if="categories.length === 0" class="empty">暂无分类</div>
    <div v-for="c in categories" :key="c.id" class="category-item">
      <span class="cat-name">{{ c.name }}</span>
      <div class="cat-actions">
        <button class="action-btn" @click="openEdit(c)">编辑</button>
        <button class="action-btn delete" @click="handleDelete(c.id)">删除</button>
      </div>
    </div>

    <div v-if="showForm" class="modal-overlay" @click.self="closeForm">
      <div class="modal small">
        <div class="modal-header"><h3>{{ editing ? '编辑分类' : '新建分类' }}</h3><button class="close-btn" @click="closeForm">✕</button></div>
        <div class="modal-content">
          <div v-if="formError" class="form-error">{{ formError }}</div>
          <div class="form-group"><label>分类名称</label><input v-model="formName" placeholder="如：手机类" @keyup.enter="handleSubmit" /></div>
        </div>
        <div class="modal-footer">
          <button class="cancel-btn" @click="closeForm">取消</button>
          <button class="submit-btn" @click="handleSubmit">确定</button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.section-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.section-header h3 { margin: 0; font-size: 16px; color: #333; }
.add-btn { padding: 6px 12px; background: #1890ff; color: #fff; border: none; border-radius: 4px; cursor: pointer; font-size: 12px; }
.add-btn:hover { background: #40a9ff; }
.empty { text-align: center; padding: 40px; color: #999; }
.category-item { display: flex; justify-content: space-between; align-items: center; padding: 10px 16px; background: #fff; border: 1px solid #e8e8e8; border-radius: 6px; margin-bottom: 8px; }
.cat-name { font-size: 14px; color: #333; font-weight: 500; }
.cat-actions { display: flex; gap: 6px; }
.action-btn { padding: 3px 8px; font-size: 12px; border: 1px solid #d9d9d9; border-radius: 4px; background: #fff; cursor: pointer; }
.action-btn:hover { border-color: #1890ff; color: #1890ff; }
.action-btn.delete:hover { border-color: #ff4d4f; color: #ff4d4f; }
.modal-overlay { position: fixed; top: 0; left: 0; right: 0; bottom: 0; background: rgba(0,0,0,0.5); display: flex; justify-content: center; align-items: center; z-index: 1000; }
.modal { background: #fff; border-radius: 8px; }
.modal.small { width: 380px; }
.modal-header { display: flex; justify-content: space-between; align-items: center; padding: 14px 18px; border-bottom: 1px solid #e0e0e0; }
.modal-header h3 { margin: 0; font-size: 15px; color: #333; }
.close-btn { background: none; border: none; font-size: 18px; cursor: pointer; color: #999; }
.modal-content { padding: 18px; }
.form-error { background: #fff2f0; border: 1px solid #ffccc7; padding: 8px 12px; border-radius: 4px; color: #ff4d4f; margin-bottom: 12px; font-size: 13px; }
.form-group { margin-bottom: 12px; }
.form-group label { display: block; font-size: 13px; color: #333; margin-bottom: 4px; font-weight: 500; }
.form-group input { width: 100%; padding: 8px 12px; border: 1px solid #d9d9d9; border-radius: 4px; font-size: 13px; box-sizing: border-box; }
.form-group input:focus { outline: none; border-color: #1890ff; }
.modal-footer { display: flex; justify-content: flex-end; gap: 12px; padding: 14px 18px; border-top: 1px solid #e0e0e0; }
.cancel-btn { padding: 8px 16px; background: #fff; border: 1px solid #d9d9d9; border-radius: 4px; cursor: pointer; font-size: 13px; }
.submit-btn { padding: 8px 16px; background: #1890ff; color: #fff; border: none; border-radius: 4px; cursor: pointer; font-size: 13px; }
</style>
