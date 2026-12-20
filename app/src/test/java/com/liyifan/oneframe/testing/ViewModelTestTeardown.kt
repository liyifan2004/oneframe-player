/*
[INPUT]: 依赖 androidx.lifecycle（ViewModel、viewModelScope）与 kotlinx.coroutines（CoroutineScope、Job、cancelAndJoin）
[OUTPUT]: 导出 CoroutineScope.cancelAndJoinScope() 与 ViewModel.cancelViewModelScopeAndJoin() 两个测试 teardown 挂起函数
[POS]: test/testing 的视图模型测试收尾基础设施。测试结束前先取消作用域再等待取消完成，保证 stateIn 等协程的后台续体不会在 MainDispatcherRule 重置主调度器之后才回到主调度器而污染后续测试。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.testing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin

/** 取消当前作用域并等待其全部子协程取消完成。 */
suspend fun CoroutineScope.cancelAndJoinScope() {
    coroutineContext[Job]?.cancelAndJoin()
}

/** 取消视图模型的 viewModelScope 并等待取消完成；测试 teardown 用它代替 viewModelScope.cancel() 与 viewModelStore.clear()。 */
suspend fun ViewModel.cancelViewModelScopeAndJoin() {
    viewModelScope.cancelAndJoinScope()
}
