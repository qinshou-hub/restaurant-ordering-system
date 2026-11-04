Component({
  properties:{items:{type:Array,value:[]},editing:{type:Boolean,value:false},selected:{type:String,value:''},zoom:{type:Number,value:1,observer:'measure'}},
  data:{width:1000,height:700,dragging:false},
  lifetimes:{ready:function(){this.measure();},detached:function(){this._gone=true;}},
    pageLifetimes:{show:function(){this.measure();},hide:function(){this.cancel();},resize:function(){this.cancel();this.measure();}},
  methods:{
    measure:function(){if(this._gone)return;this.createSelectorQuery().select('.map-viewport').boundingClientRect(r=>{if(!r||this._gone)return;const width=Math.max(300,r.width)*this.data.zoom;this.setData({width,height:width*.7});}).exec();},
    select:function(e){this.triggerEvent('select',{id:e.currentTarget.dataset.id});},
    start:function(e){if(!this.data.editing)return;const p=e.touches&&e.touches[0],item=this.data.items.find(i=>i.id===e.currentTarget.dataset.id);if(!p||!item)return;this._drag={id:item.id,x:item.x,y:item.y,px:p.clientX,py:p.clientY,touch:p.identifier};this.setData({dragging:true});this.triggerEvent('dragstart',{id:item.id});},
    move:function(e){const d=this._drag,p=d&&(e.touches||[]).find(t=>t.identifier===d.touch);if(!p)return;this.triggerEvent('dragmove',{id:d.id,x:d.x+(p.clientX-d.px)*1000/this.data.width,y:d.y+(p.clientY-d.py)*1000/this.data.width});},
    end:function(e){if(!this._drag)return;const d=this._drag,p=e&&(e.changedTouches||[]).find(t=>t.identifier===d.touch);if(p)this.triggerEvent('dragmove',{id:d.id,x:d.x+(p.clientX-d.px)*1000/this.data.width,y:d.y+(p.clientY-d.py)*1000/this.data.width});this._drag=null;this.setData({dragging:false});this.triggerEvent('dragend',{});},
    cancel:function(){if(!this._drag)return;this._drag=null;this.setData({dragging:false});this.triggerEvent('dragcancel',{});},
    stop:function(){}
  }
});
