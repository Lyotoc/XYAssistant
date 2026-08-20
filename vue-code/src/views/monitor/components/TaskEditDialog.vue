<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { saveTask, getTask } from '@/api/monitor'
import type { MonitorTask, MonitorCategory, MonitorTaskForm } from '@/api/monitor'

const props = defineProps<{ task: MonitorTask | null; categories: MonitorCategory[] }>()
const emit = defineEmits<{ close: []; saved: [] }>()

const form = ref<MonitorTaskForm>({
  accountId: 0, keyword: '', intervalMinutes: 30, enabled: 1,
  filterMode: 1, notifyEnabled: 0, notifyOnNew: 1, notifyOnPriceDrop: 1
})
const formError = ref('')
const loading = ref(false)

const modalTitle = computed(() => props.task ? '编辑监控任务' : '新建监控任务')

onMounted(async () => {
  if (props.task) {
    try {
      const res = await getTask(props.task.id)
      if (res.code === 200 && res.data) {
        form.value = { ...res.data } as any
      }
    } catch { /* ignore */ }
  }
})

const handleSubmit = async () => {
  if (!form.value.keyword?.trim()) { formError.value = '请输入关键词'; return }
  if (!form.value.accountId) { formError.value = '请选择采集账号'; return }
  formError.value = ''
  loading.value = true
  try {
    const res = await saveTask({ ...form.value, id: props.task?.id })
    if (res.code === 200) emit('saved')
    else formError.value = res.msg || '保存失败'
  } catch (e: any) {
    formError.value = e.message || '保存失败'
  } finally { loading.value = false }
}
</script>

<template>
  <div class="modal-overlay" @click.self="emit('close')">
    <div class="modal">
      <div class="modal-header">
        <h3>{{ modalTitle }}</h3>
        <button class="close-btn" @click="emit('close')">✕</button>
      </div>
      <div class="modal-content">
        <div v-if="formError" class="form-error">{{ formError }}</div>

        <div class="form-group"><label>关键词 *</label><input v-model="form.keyword" placeholder="如：iPhone 15" /></div>
        <div class="form-row">
          <div class="form-group flex-1"><label>价格下限</label><input v-model.number="form.priceMin" type="number" placeholder="0" /></div>
          <div class="form-group flex-1"><label>价格上限</label><input v-model.number="form.priceMax" type="number" placeholder="5000" /></div>
        </div>
        <div class="form-row">
          <div class="form-group flex-1"><label>采集间隔（分钟）</label><input v-model.number="form.intervalMinutes" type="number" /></div>
          <div class="form-group flex-1"><label>发布时间</label>
            <select v-model.number="form.publishDays">
              <option :value="undefined">不限</option><option :value="1">最近1天</option><option :value="3">最近3天</option>
              <option :value="7">最近7天</option><option :value="30">最近30天</option>
            </select>
          </div>
        </div>
        <div class="form-group"><label>采集账号 *</label><input v-model.number="form.accountId" type="number" placeholder="账号ID" /></div>
        <div class="form-group"><label>所属分类</label>
          <select v-model.number="form.categoryId">
            <option :value="undefined">无分类</option>
            <option v-for="c in categories" :key="c.id" :value="c.id">{{ c.name }}</option>
          </select>
        </div>

        <div class="section-divider">筛选设置</div>
        <div class="form-group"><label>筛选方式</label>
          <select v-model.number="form.filterMode">
            <option :value="1">条件筛选</option><option :value="2">AI筛选</option>
          </select>
        </div>

        <template v-if="form.filterMode === 1">
          <div class="form-row">
            <div class="form-group flex-1"><label>筛选-最低价</label><input v-model.number="form.filterPriceMin" type="number" /></div>
            <div class="form-group flex-1"><label>筛选-最高价</label><input v-model.number="form.filterPriceMax" type="number" /></div>
          </div>
          <div class="form-group"><label>关键词包含（逗号分隔）</label><input v-model="form.filterKeywordsInclude" placeholder="国行,原装" /></div>
          <div class="form-group"><label>关键词排除（逗号分隔）</label><input v-model="form.filterKeywordsExclude" placeholder="瑕疵,坏" /></div>
          <div class="form-group"><label>最低信誉分</label><input v-model.number="form.filterMinSellerCredit" type="number" /></div>
          <div class="form-group"><label>发货地区偏好</label><input v-model="form.filterLocationPref" placeholder="深圳" /></div>
        </template>

        <template v-if="form.filterMode === 2">
          <div class="form-group"><label>AI筛选描述</label>
            <textarea v-model="form.aiFilterPrompt" rows="3" placeholder="如：只关注95新以上国行iPhone，价格不超过4000"></textarea>
          </div>
        </template>

        <div class="section-divider">通知设置</div>
        <div class="form-group">
          <label class="checkbox-label"><input type="checkbox" v-model="form.notifyEnabled" :true-value="1" :false-value="0" /> 开启通知</label>
        </div>
        <template v-if="form.notifyEnabled">
          <div class="form-group"><label class="checkbox-label"><input type="checkbox" v-model="form.notifyOnNew" :true-value="1" :false-value="0" /> 新商品上架时通知</label></div>
          <div class="form-group"><label class="checkbox-label"><input type="checkbox" v-model="form.notifyOnPriceDrop" :true-value="1" :false-value="0" /> 商品降价时通知</label></div>
        </template>
      </div>
      <div class="modal-footer">
        <button class="cancel-btn" @click="emit('close')">取消</button>
        <button class="submit-btn" :disabled="loading" @click="handleSubmit">{{ loading ? '保存中...' : '确定' }}</button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.modal-overlay { position: fixed; top: 0; left: 0; right: 0; bottom: 0; background: rgba(0,0,0,0.5); display: flex; justify-content: center; align-items: center; z-index: 1000; }
.modal { background: #fff; border-radius: 8px; width: 560px; max-width: 95%; max-height: 85vh; overflow-y: auto; }
.modal-header { display: flex; justify-content: space-between; align-items: center; padding: 16px 20px; border-bottom: 1px solid #e0e0e0; position: sticky; top: 0; background: #fff; z-index: 1; }
.modal-header h3 { margin: 0; font-size: 16px; color: #333; }
.close-btn { background: none; border: none; font-size: 18px; cursor: pointer; color: #999; }
.modal-content { padding: 20px; }
.form-error { background: #fff2f0; border: 1px solid #ffccc7; padding: 8px 12px; border-radius: 4px; color: #ff4d4f; margin-bottom: 12px; font-size: 13px; }
.form-group { margin-bottom: 14px; }
.form-group label { display: block; font-size: 13px; color: #333; margin-bottom: 4px; font-weight: 500; }
.form-group input, .form-group select, .form-group textarea { width: 100%; padding: 8px 12px; border: 1px solid #d9d9d9; border-radius: 4px; font-size: 13px; font-family: inherit; box-sizing: border-box; }
.form-group input:focus { outline: none; border-color: #1890ff; }
.form-group input[type="checkbox"] { width: auto; }
.form-row { display: flex; gap: 12px; }
.flex-1 { flex: 1; }
.checkbox-label { display: flex !important; align-items: center; gap: 6px; cursor: pointer; }
.checkbox-label input { width: auto; }
.section-divider { font-size: 14px; font-weight: 600; color: #333; margin: 20px 0 12px; padding-bottom: 8px; border-bottom: 1px solid #f0f0f0; }
.modal-footer { display: flex; justify-content: flex-end; gap: 12px; padding: 16px 20px; border-top: 1px solid #e0e0e0; position: sticky; bottom: 0; background: #fff; }
.cancel-btn { padding: 8px 16px; background: #fff; border: 1px solid #d9d9d9; border-radius: 4px; cursor: pointer; font-size: 13px; }
.submit-btn { padding: 8px 16px; background: #1890ff; color: #fff; border: none; border-radius: 4px; cursor: pointer; font-size: 13px; }
.submit-btn:hover { background: #40a9ff; }
.submit-btn:disabled { background: #91caff; cursor: not-allowed; }
</style>
